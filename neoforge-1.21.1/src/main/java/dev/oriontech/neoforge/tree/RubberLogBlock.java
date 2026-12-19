package dev.oriontech.neoforge.tree;

import dev.oriontech.neoforge.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.*;

/** 도구의 미리보기에서는 변경하지 않고, 실제 껍질 제거가 적용될 때만 수액을 배출한다. */
public final class RubberLogBlock extends RotatedPillarBlock {
    public RubberLogBlock(Properties properties){super(properties);}
    @Override public BlockState getToolModifiedState(BlockState state,UseOnContext context,ItemAbility ability,boolean simulate){
        if(ability==ItemAbilities.AXE_STRIP&&context.getItemInHand().canPerformAction(ability))return ModRubberTrees.STRIPPED_LOG.get().defaultBlockState().setValue(AXIS,state.getValue(AXIS));
        return super.getToolModifiedState(state,context,ability,simulate);
    }
    @Override public void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving){
        super.onRemove(state,level,pos,next,moving);
        if(!moving&&!level.isClientSide&&next.is(ModRubberTrees.STRIPPED_LOG.get()))Block.popResource(level,pos,new ItemStack(ModItems.RUBBER_TREE_SAP.get()));
    }
}
