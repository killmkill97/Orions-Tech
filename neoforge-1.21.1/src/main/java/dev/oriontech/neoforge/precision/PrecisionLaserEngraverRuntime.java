package dev.oriontech.neoforge.precision;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.block.entity.ItemBusBlockEntity;
import dev.kmutliblock.recipe.MultiblockRecipe;
import dev.oriontech.neoforge.multiblock.RecipeMultiblockOverclockRuntime;
import dev.oriontech.neoforge.registry.ModItems;
import dev.oriontech.neoforge.registry.ModPrecisionLaserEngraver;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import java.util.List;

/** Small catalyst check for the otherwise data-driven engraver recipes. */
public final class PrecisionLaserEngraverRuntime {
    public static boolean owns(ApiMachineControllerBlockEntity controller) {
        return ModPrecisionLaserEngraver.ID.equals(controller.targetDefinitionId());
    }

    public static boolean hasCatalyst(MultiblockRecipe recipe, List<ItemBusBlockEntity> inputBuses) {
        Item catalyst = catalystFor(recipe);
        if (catalyst == null) return true;
        for (var bus : inputBuses) {
            if (bus == null || bus.isRemoved()) continue;
            for (int slot = 0; slot < bus.getContainerSize(); slot++) {
                if (bus.getItem(slot).is(catalyst)) return true;
            }
        }
        return false;
    }

    public static Item catalystFor(MultiblockRecipe recipe) {
        if (!ModPrecisionLaserEngraver.ID.equals(recipe.multiblockId())) return null;
        Item lens = catalystFor(recipe.id());
        if (lens != null || recipe.itemOutputs().isEmpty()) return lens;
        var chip = recipe.itemOutputs().getFirst().itemId();
        return chip.getNamespace().equals("orionstech") ? lensForChip(chip.getPath()) : null;
    }

    public static Item catalystFor(ResourceLocation recipeId) {
        String prefix = "precision_laser_engraver/";
        if (!recipeId.getNamespace().equals("orionstech") || !recipeId.getPath().startsWith(prefix)) return null;
        return lensForChip(recipeId.getPath().substring(prefix.length()));
    }

    private static Item lensForChip(String path) {
        return switch (path) {
            case "ram_chip" -> ModItems.RAM_LENS.get();
            case "cpu_chip" -> ModItems.CPU_LENS.get();
            case "nand_chip" -> ModItems.NAND_LENS.get();
            case "pmic_chip" -> ModItems.PMIC_LENS.get();
            case "asic_chip" -> ModItems.ASIC_LENS.get();
            case "soc_chip" -> ModItems.SOC_LENS.get();
            default -> null;
        };
    }

    public static void register() {
        dev.kmutliblock.registry.ApiContent.registerDedicatedController(ModPrecisionLaserEngraver.ID,
                () -> new net.minecraft.world.item.ItemStack(ModPrecisionLaserEngraver.ITEM.get()));
        RecipeMultiblockOverclockRuntime.register(ModPrecisionLaserEngraver.ID);
    }

    private PrecisionLaserEngraverRuntime() {}
}
