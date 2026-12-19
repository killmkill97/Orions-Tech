package dev.oriontech.neoforge.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** 전체 큐브 충돌을 가진 재료 프레임. 인접 면 등반은 FrameClimbing이 연결한다. */
public class MetalFrameBlock extends Block {
    public MetalFrameBlock(Properties properties){super(properties);}
    @Override public boolean skipRendering(BlockState state,BlockState adjacent,Direction side){
        return adjacent.is(this)||super.skipRendering(state,adjacent,side);
    }
    @Override public boolean isLadder(BlockState state,LevelReader level,BlockPos pos,LivingEntity entity){return true;}
}
