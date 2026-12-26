package dev.oriontech.neoforge.multiblock;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.block.entity.ItemBusBlockEntity;
import dev.kmutliblock.block.entity.FluidHatchBlockEntity;
import dev.kmutliblock.recipe.MultiblockRecipe;
import dev.kmutliblock.recipe.MultiblockRecipeRegistry;
import dev.oriontech.neoforge.heat.ThermalBody;
import dev.oriontech.neoforge.machine.ParallelCosts;
import dev.oriontech.neoforge.machine.MachineKind;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.machine.ProcessingRecipe;
import dev.oriontech.neoforge.machine.ProcessingRecipes;
import dev.oriontech.neoforge.registry.ModLargeChemicalReactor;
import dev.oriontech.neoforge.registry.ModMetalForming;
import dev.oriontech.neoforge.registry.ModLargeElectrolyzer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Runtime entries share the single machine's ingredient predicates and stable source IDs. */
public final class InheritedMachineRecipes {
    private static final String CATEGORY = "inherited_chemical_reactor";
    private static Map<ResourceLocation, ProcessingRecipe> sources = Map.of();

    public static boolean isInherited(MultiblockRecipe recipe) {
        return (ModMetalForming.ID.equals(recipe.multiblockId()) || ModLargeElectrolyzer.ID.equals(recipe.multiblockId())) && sources.containsKey(recipe.id())
                || CATEGORY.equals(recipe.category()) && ModLargeChemicalReactor.ID.equals(recipe.multiblockId());
    }

    public static ProcessingRecipe source(MultiblockRecipe recipe) {
        return isInherited(recipe) ? sources.get(recipe.id()) : null;
    }

    public static MultiblockRecipe adapt(ProcessingRecipe recipe) {
        return adapt(recipe, ModLargeChemicalReactor.ID, CATEGORY, "from_single");
    }

    public static MultiblockRecipe forming(ProcessingRecipe recipe, MachineKind mode) {
        return adapt(recipe, ModMetalForming.ID, mode.id(), mode.id());
    }

    public static MultiblockRecipe electrolyzer(ProcessingRecipe recipe) {
        return adapt(recipe, ModLargeElectrolyzer.ID, MachineKind.ELECTROLYZER.id(), "from_single");
    }

    private static MultiblockRecipe adapt(ProcessingRecipe recipe, ResourceLocation machine, String category, String path) {
        boolean electrolyzer = ModLargeElectrolyzer.ID.equals(machine);
        var id = machine.withSuffix("/" + path + "/" + recipe.id());
        // The registry shows representative IDs. Input matching uses the original alternatives and tags.
        var items = recipe.itemsIn().stream().flatMap(input -> java.util.stream.Stream.concat(
                input.options().stream(), input.tags().stream().flatMap(tag -> BuiltInRegistries.ITEM.getTag(tag)
                        .stream().flatMap(set -> set.stream()).map(holder -> holder.value())))
                .findFirst().stream().map(item -> new MultiblockRecipe.ItemInput(BuiltInRegistries.ITEM.getKey(item), input.count(), input.consumed()))).toList();
        return new MultiblockRecipe(id, machine, category, items,
                recipe.fluidsIn().stream().filter(stack -> !stack.isEmpty()).map(stack ->
                        new MultiblockRecipe.FluidInput(BuiltInRegistries.FLUID.getKey(stack.getFluid()), stack.getAmount())).toList(),
                recipe.itemsOut().stream().map(stack ->
                        new MultiblockRecipe.ItemOutput(BuiltInRegistries.ITEM.getKey(stack.getItem()), stack.getCount())).toList(),
                recipe.fluidsOut().stream().map(stack ->
                        new MultiblockRecipe.FluidOutput(BuiltInRegistries.FLUID.getKey(stack.getFluid()), stack.getAmount())).toList(),
                recipe.duration(), recipe.fePerTick(), "orionstech:recipe_multiblock/start",
                "orionstech:recipe_multiblock/tick", "", "", "", null, -1,
                electrolyzer ? ModLargeElectrolyzer.HEAT_PER_TICK * ThermalBody.UNIT : -1,
                electrolyzer ? ParallelCosts.FIXED : recipe.parallelCosts());
    }

    public static void rebuild(RecipeManager manager) {
        var entries = new LinkedHashMap<ResourceLocation, MultiblockRecipe>();
        var originals = new LinkedHashMap<ResourceLocation, ProcessingRecipe>();
        for (var source : ProcessingRecipes.forMachine(MachineKind.CHEMICAL_REACTOR, manager, false)) {
            var entry = adapt(source);
            entries.put(entry.id(), entry);
            originals.put(entry.id(), source);
        }
        for (var source : ProcessingRecipes.forMachine(MachineKind.ELECTROLYZER, manager, false)) {
            var entry = electrolyzer(source);
            entries.put(entry.id(), entry);
            originals.put(entry.id(), source);
        }
        for (var mode : MetalForming.MODES) {
            for (var source : ProcessingRecipes.forMachine(mode, manager, false)) {
                var entry = forming(source, mode);
                entries.put(entry.id(), entry);
                originals.put(entry.id(), source);
            }
        }
        sources = Map.copyOf(originals);
        MetalForming.rebuild(entries.values());
        MultiblockRecipeRegistry.replaceInherited(entries);
    }

    // Skip expensive inventory and output simulations for absent ingredients. The full matcher
    // still handles quantities, alternative inputs, catalysts, and parallel reservations.
    public static List<MultiblockRecipe> electrolyzerCandidates(List<ItemBusBlockEntity> buses,
                                                               List<FluidHatchBlockEntity> hatches) {
        var items = new ArrayList<ItemStack>();
        for (var bus : buses) for (var slot : bus.storedItems()) items.add(slot.getValue());
        var fluids = new ArrayList<FluidStack>();
        for (var hatch : hatches) {
            var stack = hatch.storedFluid();
            if (!stack.isEmpty()) fluids.add(stack);
        }
        var candidates = new ArrayList<MultiblockRecipe>();
        for (var recipe : MultiblockRecipeRegistry.forMultiblock(ModLargeElectrolyzer.ID)) {
            var source = source(recipe);
            if (source != null) {
                if (!source.itemsIn().isEmpty() && (items.isEmpty()
                        || items.stream().noneMatch(source.itemsIn().getFirst()::matches))) continue;
                if (!source.fluidIngredients().isEmpty() && (fluids.isEmpty()
                        || fluids.stream().noneMatch(source.fluidIngredients().getFirst()::matches))) continue;
            }
            candidates.add(recipe);
        }
        return candidates;
    }

    private static final String ROLLED_ITEMS = "orionstech_lcr_rolled_items";
    private static final String ROLLED_FLUIDS = "orionstech_lcr_rolled_fluids";

    public static void copyRolls(CompoundTag from, CompoundTag to) {
        for (var key : List.of(ROLLED_ITEMS, ROLLED_FLUIDS)) {
            if (from.contains(key)) to.put(key, from.get(key).copy());
            else to.remove(key);
        }
    }

    public static void start(ApiMachineControllerBlockEntity controller, MultiblockRecipe recipe) {
        var source = source(recipe);
        if (source == null) return;
        var level = controller.getLevel();
        var data = controller.getPersistentData();
        data.remove(ROLLED_ITEMS);
        data.remove(ROLLED_FLUIDS);
        if (!source.chanceOutputs().isEmpty()) {
            var tier = PowerTier.values()[RecipeMultiblockOverclockRuntime.selected(controller)];
            var rolled = new ListTag();
            for (int lane = 0; lane < controller.batchParallel(); lane++) {
                for (var chance : source.chanceOutputs())
                    if (level.random.nextDouble() < chance.chanceAt(tier)) rolled.add(chance.stack().save(level.registryAccess()));
            }
            data.put(ROLLED_ITEMS, rolled);
        }
        if (!source.chanceFluids().isEmpty()) {
            var rolled = new ListTag();
            for (int lane = 0; lane < controller.batchParallel(); lane++) {
                for (var chance : source.chanceFluids())
                    if (level.random.nextDouble() < chance.chance()) rolled.add(chance.stack().save(level.registryAccess()));
            }
            data.put(ROLLED_FLUIDS, rolled);
        }
    }

    public static List<ItemStack> items(ApiMachineControllerBlockEntity controller, MultiblockRecipe recipe) {
        var source = source(recipe);
        int copies = controller.batchParallel();
        var outputs = copies == 1 ? source.itemsOut() : source.itemsOut().stream()
                .map(s -> s.copyWithCount(Math.multiplyExact(s.getCount(), copies))).toList();
        if (source.chanceOutputs().isEmpty()) return outputs;
        var result = new ArrayList<>(outputs);
        if (controller.currentRecipeId().equals(recipe.id().toString())) {
            var list = controller.getPersistentData().getList(ROLLED_ITEMS, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++)
                result.add(ItemStack.parseOptional(controller.getLevel().registryAccess(), list.getCompound(i)));
        }
        return result;
    }

    public static List<FluidStack> fluids(ApiMachineControllerBlockEntity controller, MultiblockRecipe recipe) {
        var source = source(recipe);
        int copies = controller.batchParallel();
        var outputs = copies == 1 ? source.fluidsOut() : source.fluidsOut().stream()
                .map(s -> s.copyWithAmount(Math.multiplyExact(s.getAmount(), copies))).toList();
        if (source.chanceFluids().isEmpty()) return outputs;
        var result = new ArrayList<>(outputs);
        if (controller.currentRecipeId().equals(recipe.id().toString())) {
            var list = controller.getPersistentData().getList(ROLLED_FLUIDS, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++)
                result.add(FluidStack.parseOptional(controller.getLevel().registryAccess(), list.getCompound(i)));
        }
        return result;
    }

    private InheritedMachineRecipes() {}
}
