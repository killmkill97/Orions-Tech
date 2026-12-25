package dev.kmutliblock.recipe;

import dev.oriontech.neoforge.machine.ParallelCosts;

import dev.oriontech.neoforge.pressure.PressureRequirement;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.kmutliblock.Kmutliblock;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.minecraft.server.packs.resources.ResourceManager;

/** Loads the same common recipe model used by the KubeJS frontend. */
public final class MultiblockRecipeJsonReloadListener extends SimpleJsonResourceReloadListener {
    private static final Gson GSON = new Gson();

    private MultiblockRecipeJsonReloadListener() {
        super(GSON, "kmutliblock/recipes");
    }

    public static void register(AddReloadListenerEvent event) {
        event.addListener(new MultiblockRecipeJsonReloadListener());
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> entries, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, MultiblockRecipe> recipes = new LinkedHashMap<>();
        entries.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            try {
                recipes.put(entry.getKey(), parseRecipe(entry.getKey(), entry.getValue()));
            } catch (RuntimeException exception) {
                Kmutliblock.LOGGER.error("Failed to load Kmutliblock recipe {}", entry.getKey(), exception);
            }
        });
        MultiblockRecipeRegistry.replaceData(recipes);
        Kmutliblock.LOGGER.info("Loaded {} Kmutliblock JSON recipe(s)", recipes.size());
    }

    public static MultiblockRecipe parseRecipe(ResourceLocation id, JsonElement element) {
        JsonObject json = GsonHelper.convertToJsonObject(element, "multiblock recipe");
        String multiblock = GsonHelper.getAsString(json, "multiblock");
        String category = GsonHelper.getAsString(json, "category", "processing");
        MultiblockRecipeBuilder builder = new MultiblockRecipeBuilder(multiblock, category).id(id.toString());
        for (JsonElement input : GsonHelper.getAsJsonArray(json, "item_inputs", new com.google.gson.JsonArray())) {
            if (input.isJsonPrimitive()) {
                builder.item_input(input.getAsString());
            } else {
                JsonObject stack = GsonHelper.convertToJsonObject(input, "item input");
                builder.item_input(GsonHelper.getAsInt(stack, "count", 1) + "x " + GsonHelper.getAsString(stack, "item"),
                        GsonHelper.getAsBoolean(stack, "consumed", true));
            }
        }
        for (JsonElement input : GsonHelper.getAsJsonArray(json, "fluid_inputs", new com.google.gson.JsonArray())) {
            JsonObject fluid = GsonHelper.convertToJsonObject(input, "fluid input");
            builder.fluid_input(GsonHelper.getAsString(fluid, "fluid"), GsonHelper.getAsInt(fluid, "amount"));
        }
        for (JsonElement output : GsonHelper.getAsJsonArray(json, "item_outputs", new com.google.gson.JsonArray())) {
            if (output.isJsonPrimitive()) {
                builder.item_output(output.getAsString());
            } else {
                JsonObject stack = GsonHelper.convertToJsonObject(output, "item output");
                builder.item_output(GsonHelper.getAsInt(stack, "count", 1) + "x " + GsonHelper.getAsString(stack, "item"));
            }
        }
        for (JsonElement output : GsonHelper.getAsJsonArray(json, "fluid_outputs", new com.google.gson.JsonArray())) {
            JsonObject fluid = GsonHelper.convertToJsonObject(output, "fluid output");
            builder.fluid_output(GsonHelper.getAsString(fluid, "fluid"), GsonHelper.getAsInt(fluid, "amount"));
        }
        builder.duration(GsonHelper.getAsInt(json, "duration_ticks", 100));
        builder.energy_per_tick(GsonHelper.getAsLong(json, "energy_per_tick", 0L));
        if (json.has("heat_per_fe")) builder.heat_per_fe(json.get("heat_per_fe").getAsDouble());
        if (json.has("heat_per_tick")) builder.heat_per_tick(json.get("heat_per_tick").getAsDouble());
        builder.pressure(PressureRequirement.read(json));
        if (json.has("parallel_costs")) {
            var defaults = dev.oriontech.neoforge.ebf.EbfRuntime.isFurnace(ResourceLocation.parse(multiblock))
                    ? ParallelCosts.TMC : ParallelCosts.FIXED;
            var costs = ParallelCosts.read(json, defaults);
            builder.parallel_costs(costs.heat(), costs.pressure());
        }
        builder.structure(GsonHelper.getAsString(json, "required_structure", ""));
        JsonObject hooks = GsonHelper.getAsJsonObject(json, "hooks", new JsonObject());
        builder.onStart(GsonHelper.getAsString(hooks, "on_start", ""));
        builder.onProcessingTick(GsonHelper.getAsString(hooks, "on_processing_tick", ""));
        builder.onFinish(GsonHelper.getAsString(hooks, "on_finish", ""));
        builder.onFail(GsonHelper.getAsString(hooks, "on_fail", ""));
        return builder.build(id);
    }

    /** Serializes the common recipe fields used to save an active recipe. */
    public static JsonObject toJson(MultiblockRecipe recipe) {
        JsonObject json = new JsonObject();
        json.addProperty("id", recipe.id().toString());
        json.addProperty("multiblock", recipe.multiblockId().toString());
        json.addProperty("category", recipe.category());
        JsonArray itemInputs = new JsonArray();
        for (MultiblockRecipe.ItemInput input : recipe.itemInputs()) {
            JsonObject stack = stackJson(input.itemId(), input.count());
            if (!input.consumed()) stack.addProperty("consumed", false);
            itemInputs.add(stack);
        }
        json.add("item_inputs", itemInputs);
        JsonArray fluidInputs = new JsonArray();
        for (MultiblockRecipe.FluidInput input : recipe.fluidInputs()) fluidInputs.add(fluidJson(input.fluidId(), input.amountMb()));
        json.add("fluid_inputs", fluidInputs);
        JsonArray itemOutputs = new JsonArray();
        for (MultiblockRecipe.ItemOutput output : recipe.itemOutputs()) itemOutputs.add(stackJson(output.itemId(), output.count()));
        json.add("item_outputs", itemOutputs);
        JsonArray fluidOutputs = new JsonArray();
        for (MultiblockRecipe.FluidOutput output : recipe.fluidOutputs()) fluidOutputs.add(fluidJson(output.fluidId(), output.amountMb()));
        json.add("fluid_outputs", fluidOutputs);
        json.addProperty("duration_ticks", recipe.durationTicks());
        json.addProperty("energy_per_tick", recipe.energyPerTick());
        if (recipe.microHuPerFe() >= 0) json.addProperty("heat_per_fe", java.math.BigDecimal.valueOf(recipe.microHuPerFe(), 6));
        if (recipe.microHuPerTick() >= 0) json.addProperty("heat_per_tick", java.math.BigDecimal.valueOf(recipe.microHuPerTick(), 6));
        if (recipe.pressure() != null) recipe.pressure().write(json);
        // Inherited recipes must resolve missing settings against the destination machine.
        if (recipe.parallelOverride() != null) recipe.parallelOverride().write(json);
        if (!recipe.requiredStructureId().isEmpty()) json.addProperty("required_structure", recipe.requiredStructureId());
        JsonObject hooks = new JsonObject();
        hooks.addProperty("on_start", recipe.onStart());
        hooks.addProperty("on_processing_tick", recipe.onProcessingTick());
        hooks.addProperty("on_finish", recipe.onFinish());
        hooks.addProperty("on_fail", recipe.onFail());
        json.add("hooks", hooks);
        return json;
    }

    private static JsonObject stackJson(ResourceLocation id, int count) {
        JsonObject json = new JsonObject();
        json.addProperty("item", id.toString());
        json.addProperty("count", count);
        return json;
    }

    private static JsonObject fluidJson(ResourceLocation id, int amount) {
        JsonObject json = new JsonObject();
        json.addProperty("fluid", id.toString());
        json.addProperty("amount", amount);
        return json;
    }

}
