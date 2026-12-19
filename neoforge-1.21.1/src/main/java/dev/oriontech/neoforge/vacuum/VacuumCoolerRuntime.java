package dev.oriontech.neoforge.vacuum;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.block.entity.ItemBusBlockEntity;
import dev.kmutliblock.recipe.MultiblockRecipe;
import dev.oriontech.neoforge.multiblock.RecipeMultiblockOverclockRuntime;
import dev.oriontech.neoforge.registry.ModVacuumCooler;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Catalyst check for the non-consumable air intake used by the vacuum cooler. */
public final class VacuumCoolerRuntime {
    private static final ResourceLocation LIQUID_AIR_RECIPE = ResourceLocation.parse("orionstech:vacuum_cooler/liquid_air");
    private static final ResourceLocation AIR_INTAKE_ITEM = ResourceLocation.parse("orionstech:air_intake");

    public static boolean owns(ApiMachineControllerBlockEntity controller) {
        return ModVacuumCooler.ID.equals(controller.targetDefinitionId());
    }

    public static boolean requiresAirIntake(MultiblockRecipe recipe) { return LIQUID_AIR_RECIPE.equals(recipe.id()); }

    public static boolean hasCatalyst(MultiblockRecipe recipe, List<ItemBusBlockEntity> inputBuses) {
        if (!requiresAirIntake(recipe)) return true;
        for (var bus : inputBuses) {
            if (bus == null || bus.isRemoved()) continue;
            for (int slot = 0; slot < bus.getContainerSize(); slot++) {
                ItemStack stack = bus.getItem(slot);
                if (isAirIntake(stack)) return true;
            }
        }
        return false;
    }

    public static boolean isAirIntake(ItemStack stack) {
        return !stack.isEmpty() && AIR_INTAKE_ITEM.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    public static void register() {
        dev.kmutliblock.registry.ApiContent.registerDedicatedController(ModVacuumCooler.ID,
                () -> new ItemStack(ModVacuumCooler.ITEM.get()));
        RecipeMultiblockOverclockRuntime.register(ModVacuumCooler.ID);
    }

    private VacuumCoolerRuntime() {}
}
