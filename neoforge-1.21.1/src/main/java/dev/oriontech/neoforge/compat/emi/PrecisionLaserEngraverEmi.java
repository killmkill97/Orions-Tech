package dev.oriontech.neoforge.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import dev.oriontech.neoforge.client.ModGuiStyle;
import dev.oriontech.neoforge.distillation.TowerSync;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.registry.ModItems;
import dev.oriontech.neoforge.registry.ModPrecisionLaserEngraver;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Map;

/** EMI displays include the retained lens catalyst, which the Kmutliblock recipe format does not model. */
public final class PrecisionLaserEngraverEmi {
    private static final int ENERGY_PER_TICK = 512;
    private static final int DURATION_TICKS = 300;
    private static final EmiRecipeCategory CATEGORY = new EmiRecipeCategory(
            ModPrecisionLaserEngraver.ID, EmiStack.of(ModPrecisionLaserEngraver.ITEM.get()));

    public static void register(EmiRegistry registry) {
        registry.addCategory(CATEGORY);
        registry.addWorkstation(CATEGORY, EmiStack.of(ModPrecisionLaserEngraver.ITEM.get()));
        add(registry, "ram_chip", ModItems.RAM_LENS.get(), ModItems.RAM_CHIP.get());
        add(registry, "cpu_chip", ModItems.CPU_LENS.get(), ModItems.CPU_CHIP.get());
        add(registry, "nand_chip", ModItems.NAND_LENS.get(), ModItems.NAND_CHIP.get());
        add(registry, "pmic_chip", ModItems.PMIC_LENS.get(), ModItems.PMIC_CHIP.get());
        add(registry, "asic_chip", ModItems.ASIC_LENS.get(), ModItems.ASIC_CHIP.get());
        add(registry, "soc_chip", ModItems.SOC_LENS.get(), ModItems.SOC_CHIP.get());
        for (var recipe : TowerSync.laserRecipes) registry.addRecipe(new ProcessingMultiblockEmi(CATEGORY, recipe));
    }

    private static void add(EmiRegistry registry, String id, Item lens, Item chip) {
        registry.addRecipe(new Display(id, lens, chip));
    }

    private record Display(String path, Item lens, Item chip) implements EmiRecipe {
        @Override public EmiRecipeCategory getCategory() { return CATEGORY; }
        @Override public ResourceLocation getId() { return ResourceLocation.parse("orionstech:/precision_laser_engraver/" + path); }
        @Override public List<EmiIngredient> getInputs() { return List.of(EmiStack.of(ModItems.SILICON_WAFER.get()), EmiStack.of(lens),
                EmiStack.of(dev.oriontech.neoforge.registry.ModPetroleum.PHOTORESIST.fluid().get(), 100)); }
        @Override public List<EmiStack> getOutputs() { return List.of(EmiStack.of(new ItemStack(chip, 16))); }
        @Override public int getDisplayWidth() { return 170; }
        @Override public int getDisplayHeight() { return 106; }

        @Override public void addWidgets(WidgetHolder widgets) {
            widgets.addDrawable(0, 0, getDisplayWidth(), getDisplayHeight(), (graphics, mouseX, mouseY, delta) ->
                    ModGuiStyle.panel(graphics, 0, 0, getDisplayWidth(), getDisplayHeight()));
            var inputs = getInputs();
            widgets.add(new RecipeSlotWidget(inputs.get(0), 16, 29, false));
            widgets.add(new RecipeSlotWidget(inputs.get(1), 36, 29, false))
                    .appendTooltip(Component.translatable("emi.orionstech.precision_laser_engraver.lens_catalyst"));
            widgets.add(new RecipeSlotWidget(inputs.get(2), 56, 29, true));
            widgets.addFillingArrow(80, 30, DURATION_TICKS * 50);
            widgets.add(new RecipeSlotWidget(getOutputs().getFirst(), 136, 29, false)).recipeContext(this);
            widgets.add(new RecipeEnergyWidget(58, energyUsages()));
        }
    }

    private static Map<RecipeTierWidget.Tier, RecipeEnergyWidget.Usage> energyUsages() {
        var usages = new java.util.EnumMap<RecipeTierWidget.Tier, RecipeEnergyWidget.Usage>(RecipeTierWidget.Tier.class);
        int baseTier = PowerTier.forRecipePower(ENERGY_PER_TICK).ordinal();
        for (PowerTier tier : PowerTier.values()) {
            int steps = tier.ordinal() - baseTier;
            if (steps < 0) continue;
            int speed = 1 << steps;
            int duration = (DURATION_TICKS + speed - 1) / speed;
            long power = ENERGY_PER_TICK;
            for (int i = 0; i < steps; i++) power = Math.multiplyExact(power, 4L);
            usages.put(RecipeTierWidget.Tier.valueOf(tier.label()), new RecipeEnergyWidget.Usage(power, duration));
        }
        return usages;
    }

    private PrecisionLaserEngraverEmi() {}
}
