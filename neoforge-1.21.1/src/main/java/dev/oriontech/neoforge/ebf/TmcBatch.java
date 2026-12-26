package dev.oriontech.neoforge.ebf;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.recipe.MultiblockRecipe;
import dev.oriontech.neoforge.multiblock.RecipeMultiblockOverclockRuntime;
import dev.kmutliblock.recipe.MultiblockRecipe.*;
import java.util.function.Predicate;

/** One immutable reservation. Voltage, overclocking and duration are per lane. */
public record TmcBatch(MultiblockRecipe recipe, int copies) {
    public static TmcBatch plan(ApiMachineControllerBlockEntity controller, MultiblockRecipe base,
                                Predicate<TmcBatch> fits) {
        var best = new TmcBatch(base, 1);
        boolean standardOverclock = RecipeMultiblockOverclockRuntime.supportsParallel(base.multiblockId());
        int high = standardOverclock ? RecipeMultiblockOverclockRuntime.parallelLimit(controller) : EbfRuntime.parallelLimit(controller);
        if (high <= 1) return best;
        long lane = standardOverclock
                ? RecipeMultiblockOverclockRuntime.power(base, RecipeMultiblockOverclockRuntime.selected(controller))
                : EbfRuntime.cycle(controller, base, EbfRuntime.selected(controller)).power();
        if (lane > 0) {
            long capacity = 0;
            for (var hatch : standardOverclock ? RecipeMultiblockOverclockRuntime.energyHatches(controller) : EbfRuntime.energyHatches(controller))
                capacity += Math.min(Long.MAX_VALUE - capacity, hatch.capacity());
            high = (int) Math.min(high, capacity / lane);
        }
        while (best.copies < high) {
            int n = (best.copies + high + 1) / 2;
            MultiblockRecipe scaled;
            try {
                scaled = scale(base, n);
            } catch (ArithmeticException overflow) {
                high = n - 1;
                continue;
            }
            var probe = new TmcBatch(scaled, n);
            if (fits.test(probe)) best = probe;
            else high = n - 1;
        }
        return best;
    }

    public static MultiblockRecipe scale(MultiblockRecipe r, int n) {
        return new MultiblockRecipe(r.id(), r.multiblockId(), r.category(),
                r.itemInputs().stream().map(i -> i.consumed()
                        ? new ItemInput(i.itemId(), Math.multiplyExact(i.count(), n)) : i).toList(),
                r.fluidInputs().stream().map(i -> new FluidInput(i.fluidId(), Math.multiplyExact(i.amountMb(), n))).toList(),
                r.itemOutputs().stream().map(i -> new ItemOutput(i.itemId(), Math.multiplyExact(i.count(), n))).toList(),
                r.fluidOutputs().stream().map(i -> new FluidOutput(i.fluidId(), Math.multiplyExact(i.amountMb(), n))).toList(),
                r.durationTicks(), r.energyPerTick(), r.onStart(), r.onProcessingTick(), r.onFinish(), r.onFail(),
                r.requiredStructureId(), r.pressure(), r.microHuPerFe(), r.microHuPerTick(), r.parallelOverride());
    }
}
