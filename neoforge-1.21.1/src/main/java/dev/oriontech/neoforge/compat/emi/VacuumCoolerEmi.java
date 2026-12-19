package dev.oriontech.neoforge.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiStack;
import dev.oriontech.neoforge.distillation.TowerSync;
import dev.oriontech.neoforge.registry.ModVacuumCooler;

final class VacuumCoolerEmi {
    static void register(EmiRegistry registry) {
        var icon = EmiStack.of(ModVacuumCooler.ITEM.get());
        var category = new EmiRecipeCategory(ModVacuumCooler.ID, icon);
        registry.addCategory(category);
        registry.addWorkstation(category, icon);
        for (var recipe : TowerSync.vacuumCoolerRecipes) registry.addRecipe(new ProcessingMultiblockEmi(category, recipe));
    }

    private VacuumCoolerEmi() {}
}
