package dev.oriontech.neoforge.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiStack;
import dev.oriontech.neoforge.distillation.TowerSync;
import dev.oriontech.neoforge.registry.ModLargeChemicalReactor;
import dev.oriontech.neoforge.machine.MachineKind;
import dev.oriontech.neoforge.machine.ProcessingRecipe;
import dev.oriontech.neoforge.machine.ProcessingRecipes;
import dev.oriontech.neoforge.multiblock.InheritedMachineRecipes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

final class LargeChemicalReactorEmi {
    static void register(EmiRegistry registry) {
        var icon = EmiStack.of(ModLargeChemicalReactor.ITEM.get());
        var category = new EmiRecipeCategory(ModLargeChemicalReactor.ID, icon);
        registry.addCategory(category);
        registry.addWorkstation(category, icon);
        var kind = MachineKind.CHEMICAL_REACTOR;
        for (var recipe : TowerSync.chemicalReactorRecipes) {
            var display = new ProcessingRecipe(recipe.id().getPath(),
                    recipe.itemInputs().stream().map(i -> new ProcessingRecipe.ItemInput(
                            java.util.List.of(BuiltInRegistries.ITEM.get(i.itemId())), java.util.List.of(), i.count(), i.consumed())).toList(),
                    recipe.fluidInputs().stream().map(f -> new FluidStack(BuiltInRegistries.FLUID.get(f.fluidId()), f.amountMb())).toList(),
                    recipe.itemOutputs().stream().map(i -> new ItemStack(BuiltInRegistries.ITEM.get(i.itemId()), i.count())).toList(),
                    recipe.fluidOutputs().stream().map(f -> new FluidStack(BuiltInRegistries.FLUID.get(f.fluidId()), f.amountMb())).toList(),
                    (int)Math.clamp(recipe.energyPerTick(), 1, Integer.MAX_VALUE), recipe.durationTicks());
            registry.addRecipe(new OrionTechEmiPlugin.ProcessingDisplay(category, kind, display, recipe));
        }
        for (var source : ProcessingRecipes.forMachine(kind, registry.getRecipeManager(), true))
            registry.addRecipe(new OrionTechEmiPlugin.ProcessingDisplay(category, kind, source, InheritedMachineRecipes.adapt(source)));
    }

    private LargeChemicalReactorEmi() {}
}
