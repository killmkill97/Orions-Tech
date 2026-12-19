package dev.oriontech.neoforge.mixin;

import dev.kmutliblock.block.entity.ItemBusBlockEntity;
import dev.oriontech.neoforge.filter.*;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemBusBlockEntity.class)
public abstract class SlotFilterBusMixin implements Container {
    @Inject(method="setItem",at=@At("HEAD"),cancellable=true,remap=false)
    private void orionstech$set(int slot,ItemStack stack,CallbackInfo callback){
        var bus=(ItemBusBlockEntity)(Object)this;var old=bus.getItem(slot);
        if(!stack.isEmpty()&&!SlotFilters.allows((BlockEntity)bus,slot,stack)&&!(ItemStack.isSameItemSameComponents(old,stack)&&stack.getCount()<=old.getCount()))callback.cancel();
    }
    @Override public boolean canPlaceItem(int slot,ItemStack stack){return SlotFilters.allows((BlockEntity)(Object)this,slot,stack);}
    @Inject(method="findInsertSlot",at=@At("HEAD"),cancellable=true,remap=false)
    private void orionstech$find(ItemStack stack,CallbackInfoReturnable<Integer> result){
        var bus=(ItemBusBlockEntity)(Object)this;
        for(int pass=0;pass<2;pass++)for(int s=0;s<bus.getContainerSize();s++){
            var held=bus.getItem(s);if(!SlotFilters.allows((BlockEntity)bus,s,stack))continue;
            if(pass==0&&!held.isEmpty()&&ItemStack.isSameItemSameComponents(held,stack)&&held.getCount()<bus.getMaxStackSize(stack)||pass==1&&held.isEmpty()){result.setReturnValue(s);return;}
        }result.setReturnValue(-1);
    }
    @Inject(method="getItemHandler",at=@At("RETURN"),cancellable=true,remap=false)
    private void orionstech$handler(Direction side,CallbackInfoReturnable<IItemHandler> result){
        var original=result.getReturnValue();if(original==null)return;var owner=(BlockEntity)(Object)this;
        result.setReturnValue(new IItemHandler(){
            public int getSlots(){return original.getSlots();}public ItemStack getStackInSlot(int s){return original.getStackInSlot(s);}public int getSlotLimit(int s){return original.getSlotLimit(s);}
            public boolean isItemValid(int s,ItemStack stack){return SlotFilters.allows(owner,s,stack)&&original.isItemValid(s,stack);}
            public ItemStack insertItem(int s,ItemStack stack,boolean simulate){return SlotFilters.allows(owner,s,stack)?original.insertItem(s,stack,simulate):stack;}
            public ItemStack extractItem(int s,int amount,boolean simulate){return original.extractItem(s,amount,simulate);}
        });
    }
}
