package dev.oriontech.neoforge.multiblock;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.block.entity.ItemBusBlockEntity;
import dev.kmutliblock.recipe.MultiblockRecipe;
import dev.oriontech.neoforge.machine.MachineKind;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.me.ActiveCrafting;
import dev.oriontech.neoforge.me.MeHatches;
import dev.oriontech.neoforge.me.MePatternSpec;
import dev.oriontech.neoforge.me.MeMultiblocks;
import dev.oriontech.neoforge.registry.ModMetalForming;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;

import java.util.BitSet;
import java.util.Collection;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class MetalForming {
    public static final List<MachineKind> MODES = List.of(
            MachineKind.BENDER, MachineKind.WIREMILL, MachineKind.EXTRUDER, MachineKind.LATHE);
    public static final String MODE = "forming_mode";
    public static final int NORMAL = 200;
    public static final int BASE_HEAT = 512;
    private record Index(List<MultiblockRecipe> recipes, Map<Item, BitSet> byInput) {}
    private static final Map<MachineKind, Index> indices = new EnumMap<>(MachineKind.class);

    public static int mode(ApiMachineControllerBlockEntity controller) {
        return controller.getVariable(MODE) instanceof Number n ? Math.clamp(n.intValue(), 0, MODES.size()-1) : 0;
    }

    // Index only the first ingredient. The normal matcher still verifies the full batch and molds.
    static void rebuild(Collection<MultiblockRecipe> entries) {
        indices.clear();
        for (var mode : MODES) {
            var recipes = entries.stream().filter(r -> ModMetalForming.ID.equals(r.multiblockId())
                    && mode.id().equals(r.category())).toList();
            var byInput = new IdentityHashMap<Item, BitSet>();
            for (int i = 0; i < recipes.size(); i++) {
                var inputs = InheritedMachineRecipes.source(recipes.get(i)).itemsIn();
                if (inputs.isEmpty()) continue;
                var first = inputs.getFirst();
                for (var item : first.options()) byInput.computeIfAbsent(item, key -> new BitSet()).set(i);
                for (var tag : first.tags()) {
                    var values = BuiltInRegistries.ITEM.getTag(tag);
                    if (values.isPresent()) for (var holder : values.get())
                        byInput.computeIfAbsent(holder.value(), key -> new BitSet()).set(i);
                }
            }
            indices.put(mode, new Index(recipes, byInput));
        }
    }

    public static final ActiveCrafting.Adapter<MultiblockRecipe> CRAFTING = new ActiveCrafting.Adapter<>(
            MetalForming::resolve, (device, recipe) -> MeMultiblocks.configured(device.controller(), recipe)
                    && MeMultiblocks.roomForRequest(device, recipe));

    private static MultiblockRecipe resolve(ApiMachineControllerBlockEntity controller, MePatternSpec spec) {
        int tier = RecipeMultiblockOverclockRuntime.selected(controller);
        for (var mode : MODES) {
            var index = indices.get(mode);
            if (index == null) continue;
            var hits = new BitSet();
            for (var input : spec.inputs()) {
                if (input.key().isFluid()) continue;
                var found = index.byInput.get(input.key().item().getItem());
                if (found != null) hits.or(found);
            }
            for (int i = hits.nextSetBit(0); i >= 0; i = hits.nextSetBit(i + 1)) {
                var recipe = index.recipes.get(i);
                if (PowerTier.forRecipePower(recipe.energyPerTick()).ordinal() <= tier
                        && ActiveCrafting.matches(spec, InheritedMachineRecipes.source(recipe))) return recipe;
            }
        }
        return null;
    }

    public static int displayedMode(ApiMachineControllerBlockEntity controller, MultiblockRecipe recipe) {
        if (recipe != null && controller.hasActiveCraftingModule()) {
            for (int i = 0; i < MODES.size(); i++)
                if (MODES.get(i).id().equals(recipe.category())) return i;
        }
        return mode(controller);
    }

    public static List<MultiblockRecipe> candidates(ApiMachineControllerBlockEntity controller, List<ItemBusBlockEntity> buses) {
        if (controller.hasActiveCraftingModule()) {
            var requests = CRAFTING.routes(controller);
            if (!requests.isEmpty()) {
                var ready = requests.stream().filter(ActiveCrafting.Route::hasFullBatch)
                        .map(ActiveCrafting.Route::recipe).distinct().toList();
                if (!ready.isEmpty()) return ready;
            }
        }
        var index = indices.get(MODES.get(mode(controller)));
        if (index == null) return List.of();
        var hits = new BitSet();
        if (!controller.hasActiveCraftingModule() && MeMultiblocks.hasDevices(controller)) {
            // Pattern buffers can supply inputs independently of the physical buses.
            hits.set(0, index.recipes.size());
        } else {
            for (var device : MeMultiblocks.devices(controller)) {
                if (device.kind() != MeHatches.Kind.ITEM_INPUT) continue;
                for (var stored : device.data().main.entries()) {
                    if (stored.key().isFluid()) continue;
                    var found = index.byInput.get(stored.key().item().getItem());
                    if (found != null) hits.or(found);
                }
            }
            for (var bus : buses) for (var slot : bus.storedItems()) {
                var found = index.byInput.get(slot.getValue().getItem());
                if (found != null) hits.or(found);
            }
        }
        if (hits.isEmpty()) return List.of();
        int tier = RecipeMultiblockOverclockRuntime.selected(controller);
        return hits.stream().mapToObj(index.recipes::get)
                .filter(r -> PowerTier.forRecipePower(r.energyPerTick()).ordinal() <= tier).toList();
    }

    private MetalForming() {}
}
