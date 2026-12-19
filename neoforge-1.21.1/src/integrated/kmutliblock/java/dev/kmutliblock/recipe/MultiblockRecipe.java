package dev.kmutliblock.recipe;

import java.util.List;
import net.minecraft.resources.ResourceLocation;

/** Data-only processing recipe. Runtime script callbacks are held by the optional KubeJS adapter. */
public record MultiblockRecipe(
        ResourceLocation id,
        ResourceLocation multiblockId,
        String category,
        List<ItemInput> itemInputs,
        List<FluidInput> fluidInputs,
        List<ItemOutput> itemOutputs,
        List<FluidOutput> fluidOutputs,
        int durationTicks,
        long energyPerTick,
        String onStart,
        String onProcessingTick,
        String onFinish,
        String onFail,
        String requiredStructureId
) {
    public MultiblockRecipe {
        itemInputs = List.copyOf(itemInputs);
        fluidInputs = List.copyOf(fluidInputs);
        itemOutputs = List.copyOf(itemOutputs);
        fluidOutputs = List.copyOf(fluidOutputs);
        requiredStructureId = requiredStructureId == null ? "" : requiredStructureId;
        durationTicks = Math.max(1, durationTicks);
        energyPerTick = Math.max(0L, energyPerTick);
    }

    public MultiblockRecipe withItemOutputCounts(List<Integer> counts) {
        if (counts.size() != this.itemOutputs.size()) {
            throw new IllegalArgumentException("Item output count list must match the recipe output list");
        }
        List<ItemOutput> updated = new java.util.ArrayList<>(this.itemOutputs.size());
        for (int i = 0; i < this.itemOutputs.size(); i++) {
            ItemOutput output = this.itemOutputs.get(i);
            updated.add(new ItemOutput(output.itemId(), counts.get(i)));
        }
        return new MultiblockRecipe(this.id, this.multiblockId, this.category, this.itemInputs, this.fluidInputs,
                updated, this.fluidOutputs, this.durationTicks, this.energyPerTick, this.onStart,
                this.onProcessingTick, this.onFinish, this.onFail,
                this.requiredStructureId);
    }

    public record ItemInput(ResourceLocation itemId, int count, boolean consumed) {
        public ItemInput(ResourceLocation itemId, int count) { this(itemId, count, true); }
    }
    public record FluidInput(ResourceLocation fluidId, int amountMb) { }
    public record ItemOutput(ResourceLocation itemId, int count) { }
    public record FluidOutput(ResourceLocation fluidId, int amountMb) { }
}
