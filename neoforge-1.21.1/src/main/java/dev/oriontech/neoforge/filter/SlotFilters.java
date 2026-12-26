package dev.oriontech.neoforge.filter;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import java.util.*;

public final class SlotFilters {
    /** Client slots use placeholder containers. Null means this slot has no synced filter. */
    public interface SyncedSlot {
        void orionstech$setSlotRule(SlotRule rule);
        SlotRule orionstech$getSlotRule();
    }

    public static boolean allows(Slot slot, ItemStack stack) {
        var synced = ((SyncedSlot)slot).orionstech$getSlotRule();
        if (synced != null) return synced.allows(stack);
        var owner = owner(slot.container);
        // Paged bus slots map getContainerSlot() to the actual server inventory index.
        return owner == null || allows(owner, slot.getContainerSlot(), stack);
    }

    private static final String KEY="orionstech_slot_filters";
    static Set<String> configuredSlots(BlockEntity be) { return be.getPersistentData().getCompound(KEY).getAllKeys(); }
    private static final Map<BlockEntity,Map<Integer,SlotRule>> CACHE=new WeakHashMap<>();
    public static void invalidate(BlockEntity be){CACHE.remove(be);}
    public static void expandReactorInputs(BlockEntity be) {
        invalidate(be);
        expandReactorInputs(be.getPersistentData().getCompound(KEY));
    }
    static void expandReactorInputs(CompoundTag rules) {
        for (int slot = 4; slot >= 2; slot--) {
            String key = Integer.toString(slot);
            if (!rules.contains(key)) continue;
            rules.put(Integer.toString(slot + 1), rules.getCompound(key));
            rules.remove(key);
        }
    }
    static void clear(BlockEntity owner) {
        invalidate(owner);
        owner.getPersistentData().remove(KEY);
    }
    private SlotFilters(){}
    public static BlockEntity owner(Container container){
        if(container instanceof FilterInventory f)return f.filterOwner();
        if(container instanceof BlockEntity be&&(be.getClass().getName().startsWith("dev.oriontech.")||be instanceof dev.kmutliblock.block.entity.ItemBusBlockEntity))return be;
        return null;
    }
    public static SlotRule get(BlockEntity be,int slot){
        if(be==null||be.getLevel()==null)return SlotRule.NONE;
        // Sparse storage: an enormous unfiltered bus must not allocate one cache entry per empty slot.
        return CACHE.computeIfAbsent(be,b->{
            var rules=new HashMap<Integer,SlotRule>();var saved=b.getPersistentData().getCompound(KEY);
            for(String key:saved.getAllKeys())try{rules.put(Integer.parseInt(key),SlotRule.load(saved.getCompound(key),b.getLevel().registryAccess()));}catch(NumberFormatException ignored){}
            return rules;
        }).getOrDefault(slot,SlotRule.NONE);
    }
    public static boolean allows(Container c,int slot,ItemStack stack){return get(owner(c),slot).allows(stack);}
    public static boolean allows(BlockEntity be,int slot,ItemStack stack){return get(be,slot).allows(stack);}
    public static void set(BlockEntity be,int slot,SlotRule rule){
        get(be,slot);CACHE.computeIfAbsent(be,b->new HashMap<>()).put(slot,rule);
        CompoundTag all=be.getPersistentData().getCompound(KEY);if(rule.mode()==0)all.remove(Integer.toString(slot));else all.put(Integer.toString(slot),rule.save(be.getLevel().registryAccess()));
        be.getPersistentData().put(KEY,all);be.setChanged();
    }
    public static int actual(AbstractContainerMenu menu,Slot slot){
        return menu instanceof dev.kmutliblock.menu.ItemBusMenu bus?bus.actualSlotForVisibleSlot(slot.index):slot.getContainerSlot();
    }
}
