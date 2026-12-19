package dev.oriontech.neoforge.superstorage;

import dev.oriontech.neoforge.redstone.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;

public abstract class SuperStorageEntity extends BlockEntity implements ControlHost {
    private ControlFaces controls;

    protected SuperStorageEntity(BlockEntityType<?> type,BlockPos pos,BlockState state){super(type,pos,state);}
    public Control control(Direction side){return controls==null?null:controls.get(side);}
    int moduleCount(){return controls==null?0:Integer.bitCount(controls.mask());}
    public void setControl(Direction side,Control control){
        if(controls==null)controls=new ControlFaces(this);
        if(control!=null)control.configure(new Control.Settings(false,Control.Condition.STOCK,Control.Reason.ANY,1,false,0));
        controls.set(side,control);
        if(controls.mask()==0)controls=null;
        setChanged();
        if(level instanceof ServerLevel server){
            server.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);
            server.updateNeighborsAt(worldPosition,getBlockState().getBlock());
        }
    }
    protected final void contentsChanged(){
        setChanged();
        if(level instanceof ServerLevel server){
            if(controls!=null)controls.storageChanged();
            server.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
        }
    }
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries){
        super.saveAdditional(tag,registries);
        if(controls!=null)tag.put("ControlFaces",controls.save());
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries){
        super.loadAdditional(tag,registries);
        if(tag.contains("ModuleMask")){
            int mask=tag.getInt("ModuleMask");
            if(mask==(controls==null?0:controls.mask()))return;
            controls=mask==0?null:new ControlFaces(this);
            if(controls!=null)controls.restoreMask(mask);
            requestModelDataUpdate();
            if(level!=null && level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),8);
        }else controls=tag.contains("ControlFaces")?ControlFaces.load(this,tag.getCompound("ControlFaces")):null;
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries){
        var tag=saveWithoutMetadata(registries);
        tag.remove("ControlFaces");
        tag.putInt("ModuleMask",controls==null?0:controls.mask());
        return tag;
    }
}
