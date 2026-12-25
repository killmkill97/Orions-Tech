package dev.oriontech.neoforge.me;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

/** AE-independent exact resource key; stored quantity is never part of an ItemStack. */
public final class MeKey {
    private final ItemStack item;
    private final FluidStack fluid;
    private final int hash;
    private MeKey(ItemStack item,FluidStack fluid){this.item=item.isEmpty()?ItemStack.EMPTY:item.copyWithCount(1);this.fluid=fluid.isEmpty()?FluidStack.EMPTY:fluid.copyWithAmount(1);hash=isFluid()?31*fluid.getFluid().hashCode()+fluid.getComponents().hashCode():ItemStack.hashItemAndComponents(item);}
    public static MeKey of(ItemStack item){return item.isEmpty()?null:new MeKey(item,FluidStack.EMPTY);}
    public static MeKey of(FluidStack fluid){return fluid.isEmpty()?null:new MeKey(ItemStack.EMPTY,fluid);}
    public boolean matches(ItemStack stack){return !isFluid() && ItemStack.isSameItemSameComponents(item,stack);}
    public boolean matches(FluidStack stack){return isFluid() && FluidStack.isSameFluidSameComponents(fluid,stack);}
    public boolean isItem(net.minecraft.world.item.Item type){return !isFluid() && item.is(type);}
    public boolean isFluid(){return !fluid.isEmpty();}
    public ItemStack item(){return item.copy();}
    public FluidStack fluid(){return fluid.copy();}
    public net.minecraft.network.chat.Component name(){return isFluid()?fluid.getHoverName():item.getHoverName();}
    @Override public int hashCode(){return hash;}
    @Override public boolean equals(Object other){return other instanceof MeKey k&&isFluid()==k.isFluid()&&(isFluid()?FluidStack.isSameFluidSameComponents(fluid,k.fluid):ItemStack.isSameItemSameComponents(item,k.item));}
    public CompoundTag save(HolderLookup.Provider registries){var t=new CompoundTag();t.putBoolean("fluid",isFluid());t.put("key",isFluid()?fluid.save(registries):item.save(registries));return t;}
    public static MeKey load(CompoundTag t,HolderLookup.Provider registries){return t.getBoolean("fluid")?of(FluidStack.parseOptional(registries,t.getCompound("key"))):of(ItemStack.parseOptional(registries,t.getCompound("key")));}
}
