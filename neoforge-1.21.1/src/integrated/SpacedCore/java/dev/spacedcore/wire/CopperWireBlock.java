package dev.spacedcore.wire;

import com.mojang.serialization.MapCodec;
import dev.spacedcore.registry.NFContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import net.neoforged.neoforge.energy.IEnergyStorage;

public final class CopperWireBlock extends BaseEntityBlock {
    public static final BooleanProperty DOWN=BooleanProperty.create("down"),UP=BooleanProperty.create("up"),NORTH=BooleanProperty.create("north"),SOUTH=BooleanProperty.create("south"),WEST=BooleanProperty.create("west"),EAST=BooleanProperty.create("east");
    private static final VoxelShape CENTER=Block.box(6,6,6,10,10,10), DOWN_SHAPE=Block.box(6,0,6,10,6,10),UP_SHAPE=Block.box(6,10,6,10,16,10),NORTH_SHAPE=Block.box(6,6,0,10,10,6),SOUTH_SHAPE=Block.box(6,6,10,10,10,16),WEST_SHAPE=Block.box(0,6,6,6,10,10),EAST_SHAPE=Block.box(10,6,6,16,10,10);
    private final MapCodec<CopperWireBlock> codec;
    public CopperWireBlock(BlockBehaviour.Properties properties){super(properties);codec=simpleCodec(CopperWireBlock::new);registerDefaultState(stateDefinition.any().setValue(DOWN,false).setValue(UP,false).setValue(NORTH,false).setValue(SOUTH,false).setValue(WEST,false).setValue(EAST,false));}
    @Override protected MapCodec<? extends CopperWireBlock> codec(){return codec;}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState>b){b.add(DOWN,UP,NORTH,SOUTH,WEST,EAST);}
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new CopperWireBlockEntity(p,s);}
    @Override @Nullable public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> t){return l.isClientSide?null:createTickerHelper(t,NFContent.COPPER_WIRE_BLOCK_ENTITY.get(),CopperWireBlockEntity::serverTick);}
    @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moved){if(!state.is(old.getBlock()))updateConnections(level,pos);}
    @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block block,BlockPos from,boolean moving){updateConnections(level,pos);}
    @Override protected BlockState updateShape(BlockState state,Direction direction,BlockState neighbor,LevelAccessor level,BlockPos pos,BlockPos neighborPos){return state.setValue(property(direction),canConnect(level,pos,direction));}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return shapeFor(s);}
    public static VoxelShape shapeFor(BlockState s){VoxelShape shape=CENTER;if(s.getValue(DOWN))shape=Shapes.joinUnoptimized(shape,DOWN_SHAPE,BooleanOp.OR);if(s.getValue(UP))shape=Shapes.joinUnoptimized(shape,UP_SHAPE,BooleanOp.OR);if(s.getValue(NORTH))shape=Shapes.joinUnoptimized(shape,NORTH_SHAPE,BooleanOp.OR);if(s.getValue(SOUTH))shape=Shapes.joinUnoptimized(shape,SOUTH_SHAPE,BooleanOp.OR);if(s.getValue(WEST))shape=Shapes.joinUnoptimized(shape,WEST_SHAPE,BooleanOp.OR);if(s.getValue(EAST))shape=Shapes.joinUnoptimized(shape,EAST_SHAPE,BooleanOp.OR);return shape.optimize();}
    public static BooleanProperty property(Direction d){return switch(d){case DOWN->DOWN;case UP->UP;case NORTH->NORTH;case SOUTH->SOUTH;case WEST->WEST;case EAST->EAST;};}
    public static boolean isWire(Block block){return block instanceof CopperWireBlock || block instanceof TitaniumWireBlock;}
    public static boolean canConnect(LevelReader level,BlockPos pos,Direction d){
        BlockPos target=pos.relative(d);
        if(isWire(level.getBlockState(target).getBlock()))return true;
        if(level instanceof Level real && real.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,target,d.getOpposite())!=null)return true;
        return level.getBlockEntity(target) instanceof IEnergyStorage;
    }
    public static void updateConnections(Level level,BlockPos pos){if(level.isClientSide||!isWire(level.getBlockState(pos).getBlock()))return;BlockState old=level.getBlockState(pos),next=old;for(Direction d:Direction.values())next=next.setValue(property(d),canConnect(level,pos,d));if(next!=old)level.setBlock(pos,next,Block.UPDATE_CLIENTS);}
}
