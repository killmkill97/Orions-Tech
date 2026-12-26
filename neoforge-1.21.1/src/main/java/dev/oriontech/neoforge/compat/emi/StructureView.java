package dev.oriontech.neoforge.compat.emi;

import dev.kmutliblock.client.CasingCamouflageModel;
import dev.oriontech.neoforge.client.BronzeHatchModel;
import dev.oriontech.neoforge.multiblock.StructureSync.Plan;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;

/** Fusion reads this view while baking connections. Hidden layers and the outside are air. */
final class StructureView implements CasingCamouflageModel.Preview {
    private static final BlockState AIR=Blocks.AIR.defaultBlockState();
    private static final LevelLightEngine LIGHT=new LevelLightEngine(new LightChunkGetter(){
        @Override public LightChunk getChunkForLighting(int x,int z){return null;}
        @Override public BlockGetter getLevel(){return EmptyBlockGetter.INSTANCE;}
    },false,false);
    private final Plan plan;
    private final int layer;
    private final BlockState[] states, neighbors;

    StructureView(Plan plan,int layer,Block base,Block selected){
        this.plan=plan;
        this.layer=layer;
        states=new BlockState[plan.palette().size()];
        neighbors=new BlockState[states.length];
        var renderer=Minecraft.getInstance().getBlockRenderer();
        for(int i=0;i<states.length;i++){
            var block=plan.palette().get(i);
            var state=(block==base?selected:block).defaultBlockState();
            states[i]=state;
            var model=renderer.getBlockModel(state);
            neighbors[i]=!casing().isAir() && (model instanceof CasingCamouflageModel || model instanceof BronzeHatchModel)
                    ? casing() : state;
        }
    }

    private int index(int x,int y,int z){
        return Byte.toUnsignedInt(plan.cells()[(y*plan.size().getZ()+z)*plan.size().getX()+x]);
    }

    BlockState actual(int x,int y,int z){
        var state=states[index(x,y,z)];
        if (dev.oriontech.neoforge.registry.ModLargeCombustionTurbine.ID.equals(plan.id())) {
            if (state.getBlock() instanceof dev.kmutliblock.block.EnergyOutputHatchBlock)
                return state.setValue(dev.kmutliblock.block.MachinePartStateProperties.FACING, Direction.SOUTH);
            if (y == 0 && state.hasProperty(dev.kmutliblock.block.MachinePartStateProperties.FACING))
                return state.setValue(dev.kmutliblock.block.MachinePartStateProperties.FACING, Direction.DOWN);
        }
        if (dev.oriontech.neoforge.registry.ModLargeGasTurbine.ID.equals(plan.id())) {
            if (state.getBlock() instanceof dev.oriontech.neoforge.turbine.RotorHolderBlock)
                return state.setValue(dev.kmutliblock.block.MachinePartStateProperties.FACING, Direction.EAST);
            if (state.getBlock() instanceof dev.kmutliblock.block.EnergyOutputHatchBlock)
                return state.setValue(dev.kmutliblock.block.MachinePartStateProperties.FACING, Direction.WEST);
        }
        if (state.getBlock() instanceof dev.oriontech.neoforge.block.LargeMotorBlock
                && dev.oriontech.neoforge.registry.ModAirCompressor.ID.equals(plan.id()))
            return state.setValue(dev.oriontech.neoforge.block.LargeMotorBlock.FACING,z==1?Direction.SOUTH:Direction.NORTH);
        return state;
    }

    @Override public BlockState getBlockState(BlockPos pos){
        int x=pos.getX(),y=pos.getY(),z=pos.getZ();
        if((layer>=0 && layer!=y) || x<0 || y<0 || z<0
                || x>=plan.size().getX() || y>=getHeight() || z>=plan.size().getZ()) return AIR;
        return neighbors[index(x,y,z)];
    }

    @Override public BlockState casing(){return plan.materials().casing().defaultBlockState();}
    @Override public BlockEntity getBlockEntity(BlockPos pos){return null;}
    @Override public FluidState getFluidState(BlockPos pos){return getBlockState(pos).getFluidState();}
    @Override public int getHeight(){return plan.size().getY();}
    @Override public int getMinBuildHeight(){return 0;}
    @Override public float getShade(Direction direction,boolean shade){return 1;}
    @Override public LevelLightEngine getLightEngine(){return LIGHT;}
    @Override public int getBlockTint(BlockPos pos,ColorResolver resolver){return 0xffffff;}
    @Override public int getBrightness(LightLayer light,BlockPos pos){return 15;}
    @Override public int getRawBrightness(BlockPos pos,int darken){return 15;}
}
