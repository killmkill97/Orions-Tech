package dev.kmutliblock.recipe;

import dev.oriontech.neoforge.machine.ParallelCosts;

import dev.oriontech.neoforge.pressure.PressureRequirement;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/** Shared recipe builder for Java addons, KubeJS and JSON. */
public final class MultiblockRecipeBuilder {
    private final ResourceLocation multiblockId;
    private final String category;
    private final List<MultiblockRecipe.ItemInput> itemInputs = new ArrayList<>();
    private final List<MultiblockRecipe.FluidInput> fluidInputs = new ArrayList<>();
    private final List<MultiblockRecipe.ItemOutput> itemOutputs = new ArrayList<>();
    private final List<MultiblockRecipe.FluidOutput> fluidOutputs = new ArrayList<>();
    private ResourceLocation recipeId;
    private int durationTicks = 100;
    private long energyPerTick;
    private String onStart = "";
    private String onProcessingTick = "";
    private String onFinish = "";
    private String onFail = "";
    private PressureRequirement pressure;
    private long microHuPerFe = -1;
    private long microHuPerTick = -1;
    private ParallelCosts parallelCosts;
    public MultiblockRecipeBuilder parallel_costs(boolean heat, boolean pressure) {
        parallelCosts = new ParallelCosts(heat, pressure);
        return this;
    }
    public MultiblockRecipeBuilder heat_per_fe(double amount) {
        if (amount < 0 || !Double.isFinite(amount)) throw new IllegalArgumentException("Invalid heat_per_fe");
        microHuPerFe = java.math.BigDecimal.valueOf(amount).movePointRight(6).longValueExact();
        return this;
    }

    public MultiblockRecipeBuilder heat_per_tick(double amount) {
        if (amount < 0 || !Double.isFinite(amount)) throw new IllegalArgumentException("Invalid heat_per_tick");
        microHuPerTick = java.math.BigDecimal.valueOf(amount).movePointRight(6).longValueExact();
        return this;
    }
    private String requiredStructureId = "";

    public MultiblockRecipeBuilder(String multiblockId, String category) {
        this.multiblockId = parseId(multiblockId, "multiblock id");
        this.category = category == null || category.isBlank() ? "processing" : category;
    }

    public MultiblockRecipeBuilder id(String id) { this.recipeId = parseId(id, "recipe id"); return this; }
    public MultiblockRecipeBuilder item_input(String spec) {
        return item_input(spec, true);
    }
    public MultiblockRecipeBuilder item_input(String spec, boolean consumed) {
        ParsedStack parsed = parseStack(spec);
        this.itemInputs.add(new MultiblockRecipe.ItemInput(parsed.id(), parsed.count(), consumed));
        return this;
    }
    public MultiblockRecipeBuilder fluid_input(String id, int amountMb) {
        this.fluidInputs.add(new MultiblockRecipe.FluidInput(parseId(id, "fluid id"), positive(amountMb, "fluid input amount")));
        return this;
    }
    public MultiblockRecipeBuilder item_output(String spec) {
        ParsedStack parsed = parseStack(spec);
        this.itemOutputs.add(new MultiblockRecipe.ItemOutput(parsed.id(), parsed.count()));
        return this;
    }
    public MultiblockRecipeBuilder fluid_output(String id, int amountMb) {
        this.fluidOutputs.add(new MultiblockRecipe.FluidOutput(parseId(id, "fluid id"), positive(amountMb, "fluid output amount")));
        return this;
    }
    public MultiblockRecipeBuilder duration(int ticks) { this.durationTicks = positive(ticks, "duration"); return this; }
    public MultiblockRecipeBuilder energy_per_tick(long energy) {
        if (energy < 0) throw new IllegalArgumentException("energy_per_tick cannot be negative");
        this.energyPerTick = energy;
        return this;
    }
    public MultiblockRecipeBuilder onStart(String id) { this.onStart = optionalHookId(id); return this; }
    public MultiblockRecipeBuilder onProcessingTick(String id) { this.onProcessingTick = optionalHookId(id); return this; }
    public MultiblockRecipeBuilder onFinish(String id) { this.onFinish = optionalHookId(id); return this; }
    public MultiblockRecipeBuilder onFail(String id) { this.onFail = optionalHookId(id); return this; }
    public MultiblockRecipeBuilder pressure(String range, int amountPerSecond) {
        return pressure(PressureRequirement.parse(range, amountPerSecond));
    }
    public MultiblockRecipeBuilder pressure(PressureRequirement requirement) {
        this.pressure = requirement;
        return this;
    }
    public MultiblockRecipeBuilder structure(String id) {
        String value = id == null ? "" : id.trim();
        if (!value.isEmpty() && !value.matches("[a-zA-Z0-9_.-]+")) {
            throw new IllegalArgumentException("Invalid structure id: " + id);
        }
        this.requiredStructureId = value;
        return this;
    }

    public MultiblockRecipe build(ResourceLocation generatedId) {
        if (this.itemInputs.isEmpty() && this.fluidInputs.isEmpty()) {
            throw new IllegalArgumentException("A multiblock recipe needs at least one item or fluid input");
        }
        if (this.itemOutputs.isEmpty() && this.fluidOutputs.isEmpty()) {
            throw new IllegalArgumentException("A multiblock recipe needs at least one item or fluid output");
        }
        return new MultiblockRecipe(this.recipeId == null ? generatedId : this.recipeId, this.multiblockId,
                this.category, this.itemInputs, this.fluidInputs, this.itemOutputs, this.fluidOutputs,
                this.durationTicks, this.energyPerTick, this.onStart, this.onProcessingTick, this.onFinish,
                this.onFail, this.requiredStructureId, this.pressure, this.microHuPerFe, this.microHuPerTick, this.parallelCosts);
    }

    /** Builds a Java addon recipe with the ID set by {@link #id(String)}. */
    public MultiblockRecipe build() {
        if (this.recipeId == null) throw new IllegalStateException("Set a recipe ID before building");
        return build(this.recipeId);
    }

    public ResourceLocation explicitId() { return this.recipeId; }

    private static ParsedStack parseStack(String spec) {
        if (spec == null) throw new IllegalArgumentException("Item stack must not be null");
        String value = spec.trim();
        int count = 1;
        int separator = value.indexOf('x');
        if (separator > 0) {
            String maybeCount = value.substring(0, separator).trim();
            if (maybeCount.chars().allMatch(Character::isDigit)) {
                count = positive(Integer.parseInt(maybeCount), "item count");
                value = value.substring(separator + 1).trim();
            }
        }
        return new ParsedStack(parseId(value, "item id"), count);
    }

    private static ResourceLocation parseId(String value, String kind) {
        ResourceLocation id = value == null ? null : ResourceLocation.tryParse(value.trim());
        if (id == null) throw new IllegalArgumentException("Invalid " + kind + ": " + value);
        return id;
    }

    private static String optionalHookId(String id) {
        if (id == null || id.isBlank()) return "";
        return parseId(id, "hook function id").toString();
    }

    private static int positive(int value, String kind) {
        if (value <= 0) throw new IllegalArgumentException(kind + " must be greater than zero");
        return value;
    }

    private record ParsedStack(ResourceLocation id, int count) { }
}
