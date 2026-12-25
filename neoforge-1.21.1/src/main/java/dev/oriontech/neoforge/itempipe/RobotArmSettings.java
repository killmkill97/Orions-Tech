package dev.oriontech.neoforge.itempipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import java.util.*;
import net.neoforged.neoforge.fluids.FluidStack;

public final class RobotArmSettings {
    public enum Distribution {NEAREST,FARTHEST,ROUND_ROBIN,P2C}
    private final ItemStack arm;
    public final int tier;
    public boolean whitelist,matchData;
    public final TransferSettings transfer = new TransferSettings();
    public final List<FluidStack> fluids = new ArrayList<>(Collections.nCopies(9,FluidStack.EMPTY));
    public boolean allows(FluidStack stack) {
        var key=TransferSettings.canonical(stack);
        for (var filter : fluids) if (!filter.isEmpty() && (matchData
                ? FluidStack.isSameFluidSameComponents(filter,key) : filter.getFluid()==key.getFluid())) return whitelist;
        return !whitelist;
    }
    public int priority;
    public Distribution distribution=Distribution.NEAREST;
    public final List<ItemStack> filters=new ArrayList<>(Collections.nCopies(9,ItemStack.EMPTY));
    public RobotArmSettings(ItemStack arm,int tier){this.arm=arm.copyWithCount(1);this.tier=tier;}
    public ItemStack arm(){return arm.copy();}
    public boolean allows(ItemStack stack){
        boolean found=false;
        for(var filter:filters)if(!filter.isEmpty()&&(matchData?ItemStack.isSameItemSameComponents(filter,stack):filter.is(stack.getItem()))){found=true;break;}
        return whitelist==found;
    }
    public void filter(int slot,ItemStack stack){if(slot>=0&&slot<9)filters.set(slot,stack.isEmpty()?ItemStack.EMPTY:stack.copyWithCount(1));}
    public CompoundTag save(HolderLookup.Provider lookup){
        var tag=new CompoundTag();tag.put("Arm",arm.saveOptional(lookup));tag.putInt("Tier",tier);tag.putBoolean("Whitelist",whitelist);tag.putBoolean("MatchData",matchData);tag.putInt("Priority",priority);tag.putString("Distribution",distribution.name());
        var list=new ListTag();for(int i=0;i<9;i++)if(!filters.get(i).isEmpty()){var entry=new CompoundTag();entry.putInt("Slot",i);entry.put("Stack",filters.get(i).save(lookup));list.add(entry);}tag.put("Filters",list);
        var liquids = new ListTag();
        for (int i=0;i<9;i++) if (!fluids.get(i).isEmpty()) {
            var row=new CompoundTag();row.putInt("Slot",i);row.put("Fluid",fluids.get(i).save(lookup));liquids.add(row);
        }
        tag.put("Fluids",liquids);
        transfer.save(tag,lookup);
        return tag;
    }
    public static RobotArmSettings load(CompoundTag tag,HolderLookup.Provider lookup){
        var settings=new RobotArmSettings(ItemStack.parseOptional(lookup,tag.getCompound("Arm")),Math.max(0,tag.getInt("Tier")));
        settings.whitelist=tag.getBoolean("Whitelist");settings.matchData=tag.getBoolean("MatchData");settings.priority=Math.clamp(tag.getInt("Priority"),-999,999);
        try{settings.distribution=Distribution.valueOf(tag.getString("Distribution"));}catch(IllegalArgumentException ignored){}
        for(var value:tag.getList("Filters",Tag.TAG_COMPOUND)){var entry=(CompoundTag)value;settings.filter(entry.getInt("Slot"),ItemStack.parseOptional(lookup,entry.getCompound("Stack")));}
        for(var value : tag.getList("Fluids",Tag.TAG_COMPOUND)) {
            var row=(CompoundTag)value;int index=row.getInt("Slot");
            if(index>=0&&index<9)settings.fluids.set(index,TransferSettings.canonical(FluidStack.parseOptional(lookup,row.getCompound("Fluid"))));
        }
        settings.transfer.load(tag,lookup);
        return settings;
    }
}
