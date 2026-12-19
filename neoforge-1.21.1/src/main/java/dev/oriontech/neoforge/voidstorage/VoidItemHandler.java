package dev.oriontech.neoforge.voidstorage;

import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/** Ordinary automation receives ordinary-sized stacks; AE2 has a separate long-quantity MEStorage bridge. */
public final class VoidItemHandler implements dev.oriontech.neoforge.itempipe.StockCount {
    @Override public long storedCount(int slot){
        var inv=source.get();
        if(inv==null||!VoidInventory.valid(slot))return 0;
        synchronized(inv){return inv.count(slot);}
    }
    private final Supplier<VoidInventory> source;
    public VoidItemHandler(Supplier<VoidInventory> source){this.source=source;}
    public int getSlots(){return VoidInventory.SLOTS;}
    public int getSlotLimit(int slot){return VoidInventory.valid(slot)?Integer.MAX_VALUE:0;}
    public boolean isItemValid(int slot,ItemStack stack){return VoidInventory.valid(slot)&&!stack.isEmpty()&&source.get()!=null;}
    public ItemStack getStackInSlot(int slot){var inv=source.get();if(inv==null||!VoidInventory.valid(slot))return ItemStack.EMPTY;synchronized(inv){var key=inv.key(slot);return key.isEmpty()?ItemStack.EMPTY:key.copyWithCount(Math.min(inv.count(slot),key.getMaxStackSize()));}}
    public ItemStack insertItem(int slot,ItemStack stack,boolean simulate){var inv=source.get();if(inv==null||stack.isEmpty())return stack;long inserted=inv.insert(slot,stack,stack.getCount(),simulate);return inserted==0?stack:inserted==stack.getCount()?ItemStack.EMPTY:stack.copyWithCount((int)((long)stack.getCount()-inserted));}
    public ItemStack extractItem(int slot,int amount,boolean simulate){var inv=source.get();if(inv==null||!VoidInventory.valid(slot)||amount<=0)return ItemStack.EMPTY;synchronized(inv){var key=inv.key(slot);if(key.isEmpty())return ItemStack.EMPTY;long taken=inv.extract(slot,Math.min(amount,key.getMaxStackSize()),simulate);return taken==0?ItemStack.EMPTY:key.copyWithCount((int)taken);}}
}
