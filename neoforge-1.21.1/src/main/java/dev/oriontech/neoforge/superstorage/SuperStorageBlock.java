package dev.oriontech.neoforge.superstorage;

import dev.oriontech.neoforge.redstone.Control;
import dev.oriontech.neoforge.registry.ModItems;
import net.minecraft.core.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.state.BlockState;

abstract class SuperStorageBlock extends BaseEntityBlock {
    SuperStorageBlock(Properties properties){super(properties);}
    private Control port(BlockGetter level,BlockPos pos,Direction side){
        return side!=null && level.getBlockEntity(pos) instanceof SuperStorageEntity storage
                ?storage.control(side.getOpposite()):null;
    }
    @Override protected boolean isSignalSource(BlockState state){return true;}
    @Override public boolean canConnectRedstone(BlockState state,BlockGetter level,BlockPos pos,Direction side){
        return port(level,pos,side)!=null;
    }
    @Override protected int getSignal(BlockState state,BlockGetter level,BlockPos pos,Direction side){
        var port=port(level,pos,side);
        return port!=null && port.emitting()?15:0;
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving){
        if(!state.is(next.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof SuperStorageEntity storage
                && storage.moduleCount()>0){
            popResource(level,pos,new ItemStack(ModItems.REDSTONE_CONTROLLER_MODULE.get(),storage.moduleCount()));
            level.updateNeighborsAt(pos,this);
        }
        super.onRemove(state,level,pos,next,moving);
    }
}
