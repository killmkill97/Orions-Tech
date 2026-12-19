package dev.oriontech.neoforge.machine;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.ArrayList;
import java.util.List;

/** 슬롯별 예약량을 검증한 뒤 실제 처리에서만 재료를 차감한다. 서버 틱에서 원자적으로 호출한다. */
public final class MachineRecipeIO {
    private MachineRecipeIO(){}
    public static boolean consume(ProcessingRecipe recipe, MachineKind kind, NonNullList<ItemStack> items,
                                  MachineFluidStorage fluids, boolean execute) {
        int[] reserved = new int[kind.itemInputs()];
        int[] retained = execute ? new int[reserved.length] : null;
        for (var input : recipe.itemsIn()) {
            int left = input.count();
            for (int slot = 0; slot < reserved.length && left > 0; slot++) {
                ItemStack stack = items.get(slot);
                int available = stack.getCount() - reserved[slot];
                if (available <= 0 || !recipe.matchesItem(input, stack)) continue;
                int used = Math.min(left, available);
                reserved[slot] += used;
                if (execute && !input.consumed()) retained[slot] += used;
                left -= used;
            }
            if (left > 0) return false;
        }

        boolean needsPlan=false;
        for (var input : recipe.fluidIngredients()) {
            if (input.tag()!=null || !input.consumed()) {
                needsPlan=true;
                break;
            }
        }
        int[] drained;
        if(needsPlan) {
            drained=FluidInputPlan.tagged(recipe.fluidIngredients(),fluids,kind.fluidInputs());
            if(drained==null)return false;
        } else {
            drained=new int[kind.fluidInputs()];
            for (var input : recipe.fluidIngredients()) {
                int left = input.amount();
                for (int slot = 0; slot < drained.length && left > 0; slot++) {
                    FluidStack stack = fluids.tank(slot).getFluid();
                    int available = stack.getAmount() - drained[slot];
                    if (available <= 0 || stack.isEmpty() || !input.matches(stack)) continue;
                    int used = Math.min(left, available);
                    drained[slot] += used;
                    left -= used;
                }
                if (left > 0) return false;
            }
        }

        if (execute) {
            for (int slot = 0; slot < reserved.length; slot++) {
                ItemStack stack = items.get(slot).copy();
                stack.shrink(reserved[slot] - retained[slot]);
                items.set(slot, stack);
            }
            FluidStack[] remaining = new FluidStack[drained.length];
            for (int slot = 0; slot < drained.length; slot++) {
                remaining[slot] = fluids.getFluidInTank(slot);
                remaining[slot].shrink(drained[slot]);
            }
            for (int slot = 0; slot < drained.length; slot++) fluids.tank(slot).setFluid(remaining[slot]);
        }
        return true;
    }
    public static boolean output(List<ItemStack> result,List<FluidStack> liquidResult,MachineKind kind,NonNullList<ItemStack> items,MachineFluidStorage fluids,boolean execute){
        return output(result,liquidResult,kind,items,fluids,execute,(slot,stack)->true);
    }
    public static boolean output(List<ItemStack> result,List<FluidStack> liquidResult,MachineKind kind,NonNullList<ItemStack> items,MachineFluidStorage fluids,boolean execute,java.util.function.BiPredicate<Integer,ItemStack> accepts){
        return output(result,liquidResult,kind,items,fluids,execute,accepts,true);
    }
    /** Capacity-only diagnostic; never commits output or bypasses a filter during processing. */
    public static boolean outputCapacity(List<ItemStack> result,List<FluidStack> liquidResult,MachineKind kind,NonNullList<ItemStack> items,MachineFluidStorage fluids){
        return output(result,liquidResult,kind,items,fluids,false,(slot,stack)->true,false);
    }
    private static boolean output(List<ItemStack> result,List<FluidStack> liquidResult,MachineKind kind,NonNullList<ItemStack> items,MachineFluidStorage fluids,boolean execute,java.util.function.BiPredicate<Integer,ItemStack> accepts,boolean filterFluids){
        if(!fluids.fitsSingleTanks(liquidResult))return false;
        var ports=new ArrayList<dev.oriontech.neoforge.filter.OutputPlan.Port>();
        for(int i=kind.itemInputs();i<kind.itemSlots();i++){final int slot=i;ports.add(new dev.oriontech.neoforge.filter.OutputPlan.Port(()->items.get(slot),stack->items.set(slot,stack),stack->accepts.test(slot,stack),64));}
        var slots=dev.oriontech.neoforge.filter.OutputPlan.plan(ports,result);if(slots==null)return false;
        var fluidPorts=new ArrayList<dev.oriontech.neoforge.filter.FluidOutputPlan.Port>();
        for(int i=kind.fluidInputs();i<kind.fluidSlots();i++){final int index=i;fluidPorts.add(new dev.oriontech.neoforge.filter.FluidOutputPlan.Port(()->fluids.getFluidInTank(index),stack->fluids.tank(index).setFluid(stack),stack->!filterFluids||fluids.allows(index,stack),MachineFluidStorage.CAPACITY));}
        var tanks=dev.oriontech.neoforge.filter.FluidOutputPlan.plan(fluidPorts,liquidResult);if(tanks==null)return false;
        if(execute){for(int i=0;i<slots.size();i++)items.set(kind.itemInputs()+i,slots.get(i));for(int i=0;i<tanks.size();i++)fluids.tank(kind.fluidInputs()+i).setFluid(tanks.get(i));}
        return true;
    }
}
