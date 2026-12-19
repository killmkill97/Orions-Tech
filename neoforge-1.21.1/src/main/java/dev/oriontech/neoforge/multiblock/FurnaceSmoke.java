package dev.oriontech.neoforge.multiblock;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.multiblock.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/** 작동 중 용광로 공통 연기. 4틱당 1개, 초기 상승 속도 0.28. */
public final class FurnaceSmoke {
    public static final double UPWARD_SPEED=0.28;
    public static BlockPos topInteriorAir(StructureDefinition structure){
        int x=structure.width()/2,z=structure.depth()/2;
        for(int y=structure.height()-1;y>=0;y--)if(structure.keyAt(x,y,z)==' ')return new BlockPos(x,y,z);
        return null;
    }
    public static void emit(ApiMachineControllerBlockEntity controller,ServerLevel level,ResourceLocation definitionId){
        emit(controller,level,definitionId,controller.isRecipeProcessing()&&controller.functionRecipeSpeed()>0);
    }
    public static void emit(ApiMachineControllerBlockEntity controller,ServerLevel level,ResourceLocation definitionId,boolean processing){
        if(dev.oriontech.neoforge.tool.MachineWorkControl.paused(controller)||!controller.isFormed()||!processing
                ||!controller.getBlockState().getValue(MachineControllerBlock.ACTIVE)||level.getGameTime()%4!=0)return;
        var definition=MultiblockDefinitions.get(definitionId).orElse(null);if(definition==null)return;
        var structure=definition.structure(controller.formedStructureId());if(structure==null)return;
        var local=topInteriorAir(structure);if(local==null)return;
        // 닫힌 덮개는 캠프파이어 입자의 이동을 막으므로 덮개 바로 위에서 배출한다.
        if(local.getY()<structure.height()-1)local=new BlockPos(local.getX(),structure.height(),local.getZ());
        var origin=MultiblockValidator.toWorldPos(controller.getBlockPos(),controller.getBlockState().getValue(MachineControllerBlock.FACING),structure.controllerOffset(),local.getX(),local.getY(),local.getZ());
        if(!level.hasChunkAt(origin)||!level.getBlockState(origin).isAir())return;
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,origin.getX()+.5,origin.getY()+.35,origin.getZ()+.5,0,0,UPWARD_SPEED,0,1);
    }
    private FurnaceSmoke(){}
}

