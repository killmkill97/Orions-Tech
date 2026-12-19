package dev.oriontech.neoforge.trash;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.*;

/** 필터에는 실제 자원을 보관하지 않고 종류만 저장한다. */
public final class TrashFilters {
    public boolean itemWhitelist,fluidWhitelist;
    public final List<ItemStack> items=new ArrayList<>(Collections.nCopies(9,ItemStack.EMPTY));
    public final List<FluidStack> fluids=new ArrayList<>(Collections.nCopies(9,FluidStack.EMPTY));
    public boolean allows(ItemStack stack){if(stack.isEmpty())return false;boolean found=false;for(var f:items)if(!f.isEmpty()&&f.is(stack.getItem())){found=true;break;}return found==itemWhitelist;}
    public boolean allows(FluidStack stack){if(stack.isEmpty())return false;boolean found=false;for(var f:fluids)if(!f.isEmpty()&&f.is(stack.getFluid())){found=true;break;}return found==fluidWhitelist;}
    public void item(int slot,ItemStack stack){if(slot>=0&&slot<9)items.set(slot,stack.isEmpty()?ItemStack.EMPTY:stack.copyWithCount(1));}
    public void fluid(int slot,FluidStack stack){if(slot>=0&&slot<9)fluids.set(slot,stack.isEmpty()?FluidStack.EMPTY:stack.copyWithAmount(1));}
    public CompoundTag save(HolderLookup.Provider lookup){
        var tag=new CompoundTag();tag.putBoolean("ItemWhitelist",itemWhitelist);tag.putBoolean("FluidWhitelist",fluidWhitelist);
        var a=new ListTag();var b=new ListTag();
        for(int i=0;i<9;i++){
            if(!items.get(i).isEmpty()){var entry=new CompoundTag();entry.putInt("Slot",i);entry.put("Stack",items.get(i).save(lookup));a.add(entry);}
            if(!fluids.get(i).isEmpty()){var entry=new CompoundTag();entry.putInt("Slot",i);entry.put("Stack",fluids.get(i).save(lookup));b.add(entry);}
        }
        tag.put("Items",a);tag.put("Fluids",b);return tag;
    }
    public void load(CompoundTag tag,HolderLookup.Provider lookup){
        Collections.fill(items,ItemStack.EMPTY);Collections.fill(fluids,FluidStack.EMPTY);itemWhitelist=tag.getBoolean("ItemWhitelist");fluidWhitelist=tag.getBoolean("FluidWhitelist");
        for(var value:tag.getList("Items",Tag.TAG_COMPOUND)){var entry=(CompoundTag)value;item(entry.getInt("Slot"),ItemStack.parseOptional(lookup,entry.getCompound("Stack")));}
        for(var value:tag.getList("Fluids",Tag.TAG_COMPOUND)){var entry=(CompoundTag)value;fluid(entry.getInt("Slot"),FluidStack.parseOptional(lookup,entry.getCompound("Stack")));}
    }
}
