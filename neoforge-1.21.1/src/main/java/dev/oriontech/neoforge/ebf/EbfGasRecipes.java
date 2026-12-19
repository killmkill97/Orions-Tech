package dev.oriontech.neoforge.ebf;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.recipe.MultiblockRecipe;
import dev.kmutliblock.recipe.MultiblockRecipeJsonReloadListener;
import dev.kmutliblock.recipe.MultiblockRecipeRegistry;
import dev.oriontech.neoforge.machine.PowerTier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.TagsUpdatedEvent;

import java.util.*;

public final class EbfGasRecipes {
    private static final String MODE = "ebf_gas_acceleration";
    private static Map<ResourceLocation,ResourceLocation> originalIds = Map.of();
    private static Set<ResourceLocation> plainIds = Set.of();
    private static List<String> displayData = List.of();

    public static boolean enabled(ApiMachineControllerBlockEntity controller) {
        return Boolean.TRUE.equals(controller.getVariable(MODE));
    }

    public static boolean toggle(ApiMachineControllerBlockEntity controller) {
        return controller.currentRecipeId().isEmpty() && controller.setVariable(MODE, !enabled(controller));
    }

    public static boolean accepts(ApiMachineControllerBlockEntity controller, ResourceLocation id) {
        return enabled(controller) ? !plainIds.contains(id) : !originalIds.containsKey(id);
    }

    public static ResourceLocation original(ResourceLocation id) { return originalIds.getOrDefault(id, id); }
    public static List<String> displayData() { return displayData; }

    public static void rebuild(TagsUpdatedEvent event) {
        if (event.getUpdateCause() != TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) return;
        MultiblockRecipeRegistry.replaceGenerated(Map.of());
        var generated = new LinkedHashMap<ResourceLocation,MultiblockRecipe>();
        var originals = new HashMap<ResourceLocation,ResourceLocation>();
        var displays = new ArrayList<String>();
        for (var recipe : MultiblockRecipeRegistry.forMultiblock(EbfRuntime.ID)) {
            if (!eligible(recipe)) continue;
            var id = ResourceLocation.fromNamespaceAndPath("orionstech", "gas_accelerated/"
                    + recipe.id().getNamespace() + "/" + recipe.id().getPath());
            if (MultiblockRecipeRegistry.get(id).isPresent())
                throw new IllegalStateException("Duplicate generated EBF recipe " + id);
            var json = MultiblockRecipeJsonReloadListener.toJson(recipe);
            var gas = new com.google.gson.JsonObject();
            gas.addProperty("fluid", recipe.energyPerTick() <= PowerTier.HV.voltage() ? "orionstech:nitrogen" : "orionstech:argon");
            gas.addProperty("amount", 2000);
            json.getAsJsonArray("fluid_inputs").add(gas);
            json.addProperty("duration_ticks", Math.ceilDiv(4L * recipe.durationTicks(), 5L));
            json.addProperty("required_coil_grade", EbfData.required(recipe.id()));
            json.addProperty("_id", id.toString());
            generated.put(id, MultiblockRecipeJsonReloadListener.parseRecipe(id, json));
            originals.put(id, recipe.id());
            displays.add(json.toString());
        }
        MultiblockRecipeRegistry.replaceGenerated(generated);
        originalIds = Map.copyOf(originals);
        plainIds = Set.copyOf(originals.values());
        displayData = List.copyOf(displays);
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
                && recipe.itemOutputs().stream().allMatch(o -> materialForm(o.itemId(),Tags.Items.INGOTS));
    }

    private EbfGasRecipes() {}
}
