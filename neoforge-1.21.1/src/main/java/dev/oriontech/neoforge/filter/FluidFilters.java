package dev.oriontech.neoforge.filter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.*;
/** Sparse per-owner persistence. Draining and existing contents are deliberately unaffected. */
public final class FluidFilters{
    private static final String KEY="orionstech_fluid_slot_filters";
    private static final Map<BlockEntity,Map<Integer,FluidSlotRule>> CACHE=new WeakHashMap<>();
    public static void invalidate(BlockEntity be){CACHE.remove(be);}
    public static void restoreMixerLayout(BlockEntity owner) {
        invalidate(owner);
        restoreMixerLayout(owner.getPersistentData().getCompound(KEY));
    }

    static void restoreMixerLayout(net.minecraft.nbt.CompoundTag rules) {
        rules.remove("2");
        rules.remove("3");
        if (rules.contains("4")) {
            rules.put("2", rules.getCompound("4"));
            rules.remove("4");
        }
    }
    static void clear(BlockEntity owner) {
        invalidate(owner);
        owner.getPersistentData().remove(KEY);
    }
    public static FluidSlotRule get(BlockEntity be,int slot){
        if(be==null||be.getLevel()==null)return FluidSlotRule.NONE;
        return CACHE.computeIfAbsent(be,b->{var rules=new HashMap<Integer,FluidSlotRule>();var saved=b.getPersistentData().getCompound(KEY);for(String key:saved.getAllKeys())try{rules.put(Integer.parseInt(key),FluidSlotRule.load(saved.getCompound(key),b.getLevel().registryAccess()));}catch(NumberFormatException ignored){}return rules;}).getOrDefault(slot,FluidSlotRule.NONE);
    }
    public static boolean allows(BlockEntity be,int slot,FluidStack stack){return get(be,slot).allows(stack);}
    public static void set(BlockEntity be,int slot,FluidSlotRule rule){get(be,slot);CACHE.computeIfAbsent(be,b->new HashMap<>()).put(slot,rule);var all=be.getPersistentData().getCompound(KEY);if(rule.mode()==0)all.remove(Integer.toString(slot));else all.put(Integer.toString(slot),rule.save(be.getLevel().registryAccess()));be.getPersistentData().put(KEY,all);be.setChanged();}
    private FluidFilters(){}
}
