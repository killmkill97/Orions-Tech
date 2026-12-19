package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.registry.ModItems;
import net.minecraft.world.item.Item;

/** Shared tint palette for lens item sprites and the precision engraver beam. */
public final class PrecisionLensColors {
    public static final int RAM = 0xFF62C0D2;
    public static final int CPU = 0xFFE3A271;
    public static final int NAND = 0xFFDFD7AB;
    public static final int PMIC = 0xFFA1BA79;
    public static final int ASIC = 0xFFE6B1E7;
    public static final int SOC = 0xFF8FB4DF;

    private PrecisionLensColors() {}

    public static int forItem(Item item) {
        if (item == ModItems.RAM_LENS.get()) return RAM;
        if (item == ModItems.CPU_LENS.get()) return CPU;
        if (item == ModItems.NAND_LENS.get()) return NAND;
        if (item == ModItems.PMIC_LENS.get()) return PMIC;
        if (item == ModItems.ASIC_LENS.get()) return ASIC;
        if (item == ModItems.SOC_LENS.get()) return SOC;
        return 0xFFFFFFFF;
    }

    public static int forRecipe(String recipeId) {
        String path = recipeId == null ? "" : recipeId;
        int namespaceSeparator = path.indexOf(':');
        if (namespaceSeparator >= 0) path = path.substring(namespaceSeparator + 1);
        int pathSeparator = path.lastIndexOf('/');
        if (pathSeparator >= 0) path = path.substring(pathSeparator + 1);
        return switch (path) {
            case "ram_chip" -> RAM & 0xFFFFFF;
            case "cpu_chip" -> CPU & 0xFFFFFF;
            case "nand_chip" -> NAND & 0xFFFFFF;
            case "pmic_chip" -> PMIC & 0xFFFFFF;
            case "asic_chip" -> ASIC & 0xFFFFFF;
            case "soc_chip" -> SOC & 0xFFFFFF;
            default -> 0x49EFFF;
        };
    }
}
