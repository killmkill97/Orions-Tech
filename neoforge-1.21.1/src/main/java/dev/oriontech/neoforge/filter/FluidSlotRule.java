package dev.oriontech.neoforge.filter;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.fluids.FluidStack;
/** Fluid identity and component comparison are independent; amount is never a filter criterion. */
public record FluidSlotRule(int mode,FluidStack exemplar,boolean fluid,boolean components,String keys){
    public static final FluidSlotRule NONE=new FluidSlotRule(0,FluidStack.EMPTY,true,false,"");
    public FluidSlotRule{exemplar=exemplar.isEmpty()?FluidStack.EMPTY:exemplar.copyWithAmount(1);keys=keys.trim();}
    public boolean allows(FluidStack stack){return mode==0||mode==2&&!stack.isEmpty()&&(!fluid||exemplar.is(stack.getFluid()))&&(!components||SlotRule.sameComponents(exemplar,stack,keys));}
    public CompoundTag save(HolderLookup.Provider registries){var t=new CompoundTag();t.putInt("mode",mode);t.putBoolean("fluid",fluid);t.putBoolean("components",components);t.putString("keys",keys);if(!exemplar.isEmpty())t.put("exemplar",exemplar.save(registries));return t;}
    public static FluidSlotRule load(CompoundTag t,HolderLookup.Provider registries){int mode=t.getInt("mode");return mode<1||mode>2?NONE:new FluidSlotRule(mode,FluidStack.parseOptional(registries,t.getCompound("exemplar")),t.getBoolean("fluid"),t.getBoolean("components"),t.getString("keys"));}
}
