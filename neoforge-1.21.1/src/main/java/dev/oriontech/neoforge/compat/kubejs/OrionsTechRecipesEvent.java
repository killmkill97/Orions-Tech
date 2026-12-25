package dev.oriontech.neoforge.compat.kubejs;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.kmutliblock.recipe.MultiblockRecipeJsonReloadListener;
import dev.latvian.mods.kubejs.event.KubeEvent;
import dev.latvian.mods.kubejs.generator.KubeDataGenerator;
import dev.latvian.mods.kubejs.script.ConsoleJS;
import dev.oriontech.neoforge.generator.GeneratorRecipe;
import dev.oriontech.neoforge.machine.DataMachineRecipe;
import dev.oriontech.neoforge.machine.MachineKind;
import dev.oriontech.neoforge.machine.OreWashingByproductRecipe;
import dev.oriontech.neoforge.multiblock.DataSteamFurnaceRecipe;
import dev.oriontech.neoforge.precision.PrecisionLaserEngraverRuntime;
import dev.oriontech.neoforge.registry.ModGenerators;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Server scripts supply the same fields as an OT recipe, without the loader or hook boilerplate. */
public final class OrionsTechRecipesEvent implements KubeEvent {
    private final KubeDataGenerator generator;
    private final Set<ResourceLocation> added = new HashSet<>();

    OrionsTechRecipesEvent(KubeDataGenerator generator) {
        this.generator = generator;
    }

    public void add(String machine, JsonObject data) {
        add(machine, "", data);
    }

    public void add(String machine, String id, JsonObject data) {
        try {
            String kind = machine.startsWith("orionstech:") ? machine.substring("orionstech:".length()) : machine;
            if (id == null || id.isBlank()) {
                // Keep recipe references stable across reloads and JS object key reordering.
                String source = kind + "\n" + GsonHelper.toStableString(data);
                id = UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8)).toString();
            }
            var key = ResourceLocation.parse(id.contains(":") ? id : "kubejs:" + id);
            if (key.getPath().endsWith(".json")
                    || Arrays.stream(key.getPath().split("/", -1)).anyMatch(s -> s.isEmpty() || s.equals(".") || s.equals("..")))
                throw new IllegalArgumentException("Expected a recipe ID without a file extension");
            var json = data.deepCopy();
            String directory = "recipe/";
            switch (kind) {
                case "thermobaric_metallurgical_complex", "electric_blast_furnace", "distillation_tower", "large_chemical_reactor",
                     "precision_laser_engraver", "vacuum_cooler" -> {
                    multiblock(key, kind, json);
                    directory = "kmutliblock/recipes/";
                }
                case "generator" -> {
                    var recipe = GeneratorRecipe.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow();
                    if (!Set.of(ModGenerators.STEAM_TURBINE, ModGenerators.GAS_TURBINE,
                            ModGenerators.COMBUSTION_GENERATOR).contains(recipe.generator()))
                        throw new IllegalArgumentException("Unknown OT generator " + recipe.generator());
                    json.addProperty("type", "orionstech:generator");
                }
                case "steam_furnace" -> {
                    var recipe = DataSteamFurnaceRecipe.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow();
                    recipe.itemInputs().forEach(input -> input.items().forEach(OrionsTechRecipesEvent::checkItem));
                    checkItem(recipe.itemOutput().item());
                    json.addProperty("type", "orionstech:steam_furnace");
                }
                case "ore_washing_byproduct" -> {
                    var recipe = OreWashingByproductRecipe.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow();
                    checkItem(recipe.item());
                    recipe.chanceProfile();
                    json.addProperty("type", "orionstech:ore_washing_byproduct");
                }
                default -> machine(key, kind, json);
            }
            if (key.getNamespace().equals("orionstech") && (key.getPath().startsWith("gas_accelerated/")
                    || OrionsTechRecipesEvent.class.getResource("/data/orionstech/" + directory + key.getPath() + ".json") != null))
                throw new IllegalArgumentException("Use a new ID instead of a built-in OT recipe ID");
            if (!added.add(key)) throw new IllegalArgumentException("Duplicate recipe ID");
            generator.json(key.withPrefix(directory), json);
        } catch (RuntimeException invalid) {
            ConsoleJS.SERVER.error(OrionsTechKubeJSPlugin.EVENT_GROUP + ".recipes [" + machine + " / " + id + "] " + invalid.getMessage());
        }
    }

    private static void machine(ResourceLocation key, String name, JsonObject json) {
        var kind = Arrays.stream(MachineKind.values()).filter(k -> k.id().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown OT machine"));
        json.addProperty("type", "orionstech:machine");
        json.addProperty("machine", name);
        var recipe = DataMachineRecipe.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow();
        recipe.itemInputs().forEach(input -> input.item().ifPresent(OrionsTechRecipesEvent::checkItem));
        recipe.itemOutputs().forEach(output -> checkItem(output.item()));
        recipe.chanceOutputs().forEach(output -> checkItem(output.item()));
        recipe.fluidInputs().forEach(input -> { if (input.fluid() != null) checkFluid(input.fluid()); });
        recipe.fluidOutputs().forEach(output -> checkFluid(output.fluid()));
        if (recipe.itemOutputs().size() + recipe.chanceOutputs().size() > kind.itemOutputs()
                || recipe.convert(key.toString(), kind) == null)
            throw new IllegalArgumentException("Check input/output slots, ingredient IDs and machine requirements");
    }

    private static void multiblock(ResourceLocation key, String name, JsonObject json) {
        boolean ebf = name.equals("electric_blast_furnace") || name.equals("thermobaric_metallurgical_complex");
        boolean tower = name.equals("distillation_tower");
        json.addProperty("multiblock", "orionstech:" + name);
        if (!json.has("category")) json.addProperty("category", ebf ? "blast_furnace" : tower ? "distillation" : name);
        String hook = ebf ? "orionstech:ebf/" : tower ? "orionstech:tower/" : "orionstech:recipe_multiblock/";
        var hooks = new JsonObject();
        hooks.addProperty("on_start", hook + "start");
        hooks.addProperty("on_processing_tick", hook + "tick");
        json.add("hooks", hooks);
        if (ebf) {
            int grade = GsonHelper.getAsInt(json, "required_coil_grade", 1);
            if (grade < 1) throw new IllegalArgumentException("required_coil_grade must be positive");
            json.addProperty("required_coil_grade", grade);
            // Adding a scripted process should not disable existing furnace recipes by default.
            json.addProperty("restrict_input_smelting", GsonHelper.getAsBoolean(json, "restrict_input_smelting", false));
        }
        if (GsonHelper.getAsLong(json, "energy_per_tick") < 1 || GsonHelper.getAsInt(json, "duration_ticks") < 1)
            throw new IllegalArgumentException("energy_per_tick and duration_ticks must be positive");
        var recipe = MultiblockRecipeJsonReloadListener.parseRecipe(key, json);
        for (String field : new String[]{"item_inputs", "fluid_inputs", "item_outputs", "fluid_outputs"}) {
            if (!json.has(field)) continue;
            for (var entry : json.getAsJsonArray(field)) {
                if (!entry.isJsonObject()) continue;
                var stack = entry.getAsJsonObject();
                boolean catalyst = !GsonHelper.getAsBoolean(stack, "consumed", true);
                if (stack.has("tag") || catalyst && !(name.equals("large_chemical_reactor") && field.equals("item_inputs")) || stack.has("chance"))
                    throw new IllegalArgumentException("Multiblocks require exact stacks. Use chance_item_outputs for optional items");
            }
        }
        var lens = PrecisionLaserEngraverRuntime.catalystFor(recipe);
        if (lens != null) {
            if (recipe.fluidInputs().stream().noneMatch(f -> f.fluidId().equals(dev.oriontech.neoforge.registry.ModPetroleum.PHOTORESIST.fluid().getId()) && f.amountMb() == 100))
                throw new IllegalArgumentException("Chip engraving requires 100 mB of orionstech:photoresist");
            if (recipe.itemInputs().stream().anyMatch(i -> BuiltInRegistries.ITEM.get(i.itemId()) == lens))
                throw new IllegalArgumentException("The chip lens is already included as a catalyst");
        }
        if (tower && (!recipe.itemInputs().isEmpty() || !recipe.itemOutputs().isEmpty()
                || json.has("chance_item_outputs") && !json.getAsJsonArray("chance_item_outputs").isEmpty()))
            throw new IllegalArgumentException("Distillation towers only support fluids");
        recipe.itemInputs().forEach(input -> checkItem(input.itemId()));
        recipe.itemOutputs().forEach(output -> checkItem(output.itemId()));
        recipe.fluidInputs().forEach(input -> checkFluid(input.fluidId()));
        recipe.fluidOutputs().forEach(output -> checkFluid(output.fluidId()));
        if (json.has("chance_item_outputs")) {
            for (var entry : json.getAsJsonArray("chance_item_outputs")) {
                var output = entry.getAsJsonObject();
                checkItem(ResourceLocation.parse(GsonHelper.getAsString(output, "item")));
                int count = GsonHelper.getAsInt(output, "count", 1);
                double chance = GsonHelper.getAsDouble(output, "chance");
                if (count < 1 || count > 9999 || !Double.isFinite(chance) || chance < 0 || chance > 1)
                    throw new IllegalArgumentException("Invalid chance_item_outputs count or chance");
            }
        }
    }

    private static void checkItem(ResourceLocation id) {
        if (BuiltInRegistries.ITEM.get(id) == Items.AIR) throw new IllegalArgumentException("Invalid item " + id);
    }

    private static void checkFluid(ResourceLocation id) {
        if (id == null || BuiltInRegistries.FLUID.get(id) == Fluids.EMPTY) throw new IllegalArgumentException("Invalid fluid " + id);
    }
}
