package dev.oriontech.neoforge.ebf;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.recipe.MultiblockRecipe;
import dev.kmutliblock.recipe.MultiblockRecipeJsonReloadListener;
import dev.kmutliblock.recipe.MultiblockRecipeRegistry;
import dev.oriontech.neoforge.machine.PowerTier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.TagsUpdatedEvent;

import java.util.*;

public final class EbfGasRecipes {
    // Hot ingots qualify for acceleration without becoming usable as ordinary ingots.
    private static final TagKey<Item> HOT_INGOTS = TagKey.create(Registries.ITEM, ResourceLocation.parse("orionstech:hot_ingots"));
    private static final String MODE = "ebf_gas_acceleration";
    private static Map<ResourceLocation,ResourceLocation> originalIds = Map.of();
    private static Set<ResourceLocation> acceleratedIds = Set.of();
    private static Set<ResourceLocation> plainIds = Set.of();
    private static List<String> displayData = List.of();

    public static boolean enabled(ApiMachineControllerBlockEntity controller) {
        return Boolean.TRUE.equals(controller.getVariable(MODE));
    }

    public static boolean toggle(ApiMachineControllerBlockEntity controller) {
        return controller.currentRecipeId().isEmpty() && controller.setVariable(MODE, !enabled(controller));
    }

    public static boolean accepts(ApiMachineControllerBlockEntity controller, ResourceLocation id) {
        return enabled(controller) ? !plainIds.contains(id) : !acceleratedIds.contains(id);
    }

    public static ResourceLocation original(ResourceLocation id) { return originalIds.getOrDefault(id, id); }
    public static List<String> displayData() { return displayData; }

    public static void rebuild(TagsUpdatedEvent event) {
        if (event.getUpdateCause() != TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) return;
        MultiblockRecipeRegistry.replaceGenerated(Map.of());
        var generated = new LinkedHashMap<ResourceLocation,MultiblockRecipe>();
        var originals = new HashMap<ResourceLocation,ResourceLocation>();
        var displays = new ArrayList<String>();
        var plain = new HashSet<ResourceLocation>();
        var accelerated = new HashSet<ResourceLocation>();
        for (var machine : List.of(EbfRuntime.ID, EbfRuntime.TMC)) {
            for (var recipe : MultiblockRecipeRegistry.forMultiblock(machine)) {
                int grade = EbfData.required(recipe.id());
                boolean inherited = machine.equals(EbfRuntime.ID);
                if (inherited) {
                    var id = derived("tmc_inherited", recipe.id());
                    var copy = MultiblockRecipeJsonReloadListener.toJson(recipe);
                    copy.addProperty("multiblock", EbfRuntime.TMC.toString());
                    add(generated, displays, id, copy, grade);
                    originals.put(id, recipe.id());
                }
                if (!eligible(recipe)) continue;
                for (int i = 0; i < (inherited ? 2 : 1); i++) {
                    var base = i == 0 ? recipe : generated.get(derived("tmc_inherited", recipe.id()));
                    boolean tmc = EbfRuntime.TMC.equals(base.multiblockId());
                    var id = derived("gas_accelerated", base.id());
                    var json = MultiblockRecipeJsonReloadListener.toJson(base);
                    var gas = new com.google.gson.JsonObject();
                    gas.addProperty("fluid", base.energyPerTick() <= PowerTier.HV.voltage() ? "orionstech:nitrogen" : "orionstech:argon");
                    gas.addProperty("amount", tmc ? 4000 : 2000);
                    json.getAsJsonArray("fluid_inputs").add(gas);
                    json.addProperty("duration_ticks", Math.ceilDiv((tmc ? 3L : 4L) * base.durationTicks(), 5L));
                    add(generated, displays, id, json, grade);
                    originals.put(id, recipe.id());
                    accelerated.add(id);
                    plain.add(base.id());
                }
            }
        }
        MultiblockRecipeRegistry.replaceGenerated(generated);
        originalIds = Map.copyOf(originals);
        plainIds = Set.copyOf(plain);
        acceleratedIds = Set.copyOf(accelerated);
        displayData = List.copyOf(displays);
    }

    private static ResourceLocation derived(String prefix, ResourceLocation id) {
        return ResourceLocation.fromNamespaceAndPath("orionstech", prefix + "/" + id.getNamespace() + "/" + id.getPath());
    }

    private static void add(Map<ResourceLocation,MultiblockRecipe> generated, List<String> displays,
                            ResourceLocation id, com.google.gson.JsonObject json, int grade) {
        if (generated.containsKey(id) || MultiblockRecipeRegistry.get(id).isPresent())
            throw new IllegalStateException("Duplicate generated furnace recipe " + id);
        json.addProperty("required_coil_grade", grade);
        json.addProperty("_id", id.toString());
        generated.put(id, MultiblockRecipeJsonReloadListener.parseRecipe(id, json));
        displays.add(json.toString());
    }

    private static boolean materialForm(ResourceLocation item, net.minecraft.tags.TagKey<net.minecraft.world.item.Item> group) {
        var holder = BuiltInRegistries.ITEM.get(item).builtInRegistryHolder();
        if (holder.is(group)) return true;
        // Some packs publish a material subtag without including it in the aggregate tag.
        String prefix = group.location().getPath() + "/";
        return holder.tags().anyMatch(tag -> tag.location().getNamespace().equals(group.location().getNamespace())
                && tag.location().getPath().startsWith(prefix));
    }

    private static boolean eligible(MultiblockRecipe recipe) {
        return recipe.energyPerTick() > 0 && recipe.energyPerTick() <= PowerTier.LUV.voltage()
                && !recipe.itemInputs().isEmpty() && !recipe.itemOutputs().isEmpty()
                && recipe.itemInputs().stream().allMatch(i -> materialForm(i.itemId(),Tags.Items.DUSTS))
                && recipe.itemOutputs().stream().allMatch(o -> materialForm(o.itemId(),Tags.Items.INGOTS)
                        || BuiltInRegistries.ITEM.get(o.itemId()).builtInRegistryHolder().is(HOT_INGOTS));
    }

    private EbfGasRecipes() {}
}
