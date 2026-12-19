package dev.oriontech.neoforge.compat.emi;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.TextWidget;
import dev.emi.emi.api.widget.WidgetHolder;
import dev.kmutliblock.recipe.MultiblockRecipe;
import dev.oriontech.neoforge.client.FluidTooltip;
import dev.oriontech.neoforge.client.ModGuiStyle;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.multiblock.RecipeMultiblockOverclockRuntime;
import dev.oriontech.neoforge.precision.PrecisionLaserEngraverRuntime;
import dev.oriontech.neoforge.vacuum.VacuumCoolerRuntime;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

record ProcessingMultiblockEmi(EmiRecipeCategory category, MultiblockRecipe recipe) implements EmiRecipe {
    @Override public EmiRecipeCategory getCategory() { return category; }
    @Override public ResourceLocation getId() { return recipe.id().withPrefix("/"); }
    @Override public List<EmiIngredient> getInputs() {
        var inputs = new ArrayList<EmiIngredient>();
        for (var i : recipe.itemInputs()) inputs.add(EmiStack.of(BuiltInRegistries.ITEM.get(i.itemId()), i.count()));
        var lens = PrecisionLaserEngraverRuntime.catalystFor(recipe);
        if (lens != null) inputs.add(EmiStack.of(lens));
        for (var i : recipe.fluidInputs()) inputs.add(EmiStack.of(BuiltInRegistries.FLUID.get(i.fluidId()), i.amountMb()));
        return inputs;
    }
    @Override public List<EmiStack> getOutputs() {
        var outputs = new ArrayList<EmiStack>();
        for (var o : recipe.itemOutputs()) outputs.add(EmiStack.of(BuiltInRegistries.ITEM.get(o.itemId()), o.count()));
        for (var o : recipe.fluidOutputs()) outputs.add(EmiStack.of(BuiltInRegistries.FLUID.get(o.fluidId()), o.amountMb()));
        return outputs;
    }
    private static final int INPUT_X = 55, OUTPUT_X = 132;
    private static final int FIRST_ROW_Y = 22, ROW_HEIGHT = 22;
    private static final int TEXT = 0xFF404040;

    private int rows(int inputs, int outputs) {
        return Math.max(1, Math.max(inputs, outputs));
    }

    private int fluidY() {
        return FIRST_ROW_Y + ROW_HEIGHT * rows(itemInputCount(), recipe.itemOutputs().size());
    }

    private int itemInputCount() {
        return recipe.itemInputs().size() + (PrecisionLaserEngraverRuntime.catalystFor(recipe) == null ? 0 : 1);
    }

    private int footerY() {
        return fluidY() + ROW_HEIGHT * rows(recipe.fluidInputs().size(), recipe.fluidOutputs().size()) + 7;
    }

    @Override public int getDisplayWidth() { return 176; }
    @Override public int getDisplayHeight() { return footerY() + 46; }

    @Override public void addWidgets(WidgetHolder widgets) {
        int footer = footerY();
        widgets.addDrawable(0, 0, getDisplayWidth(), getDisplayHeight(), (g, x, y, delta) -> {
            ModGuiStyle.panel(g, 0, 0, getDisplayWidth(), getDisplayHeight());
            g.fill(8, footer - 5, getDisplayWidth() - 8, footer - 4, 0xFF999999);
        });
        widgets.addText(Component.translatable("screen.orionstech.machine.input"), INPUT_X + 9, 8, TEXT, false)
                .horizontalAlign(TextWidget.Alignment.CENTER);
        widgets.addText(Component.translatable("screen.orionstech.machine.output"), OUTPUT_X + 9, 8, TEXT, false)
                .horizontalAlign(TextWidget.Alignment.CENTER);

        var inputs = getInputs();
        var outputs = getOutputs();
        int itemsIn = itemInputCount(), itemsOut = recipe.itemOutputs().size();
        addRows(widgets, FIRST_ROW_Y, false, inputs.subList(0, itemsIn), outputs.subList(0, itemsOut));
        addRows(widgets, fluidY(), true, inputs.subList(itemsIn, inputs.size()), outputs.subList(itemsOut, outputs.size()));
        widgets.addFillingArrow(89, (FIRST_ROW_Y + footer - 7) / 2 - 9, recipe.durationTicks() * 50);
        var usages = new EnumMap<RecipeTierWidget.Tier, RecipeEnergyWidget.Usage>(RecipeTierWidget.Tier.class);
        for (var tier : PowerTier.values()) {
            if (tier.ordinal() < PowerTier.forRecipePower(recipe.energyPerTick()).ordinal()) continue;
            int speed = RecipeMultiblockOverclockRuntime.speed(recipe, tier.ordinal());
            usages.put(RecipeTierWidget.Tier.valueOf(tier.label()), new RecipeEnergyWidget.Usage(
                    RecipeMultiblockOverclockRuntime.power(recipe, tier.ordinal()),
                    RecipeMultiblockOverclockRuntime.coilDuration(recipe.durationTicks(), 1, speed)));
        }
        widgets.add(new RecipeEnergyWidget(footer, usages));
    }

    private void addRows(WidgetHolder widgets, int y, boolean fluid, List<EmiIngredient> inputs, List<EmiStack> outputs) {
        String label = fluid ? "screen.orionstech.tank.fluid" : "emi.orionstech.vacuum_cooler.item";
        widgets.addText(Component.translatable(label), 10, y + 5, TEXT, false);
        for (int i = 0; i < rows(inputs.size(), outputs.size()); i++) {
            int top = y + i * ROW_HEIGHT;
            var input = widgets.add(new RecipeSlotWidget(i < inputs.size() ? inputs.get(i) : EmiStack.EMPTY, INPUT_X, top, fluid));
            if (!fluid && i == 0 && !inputs.isEmpty() && VacuumCoolerRuntime.requiresAirIntake(recipe))
                input.appendTooltip(Component.translatable("emi.orionstech.vacuum_cooler.catalyst"));
            if (!fluid && i == recipe.itemInputs().size() && i < inputs.size())
                input.appendTooltip(Component.translatable("emi.orionstech.precision_laser_engraver.lens_catalyst"));
            var output = widgets.add(new RecipeSlotWidget(i < outputs.size() ? outputs.get(i) : EmiStack.EMPTY, OUTPUT_X, top, fluid));
            if (i < outputs.size()) {
                output.recipeContext(this);
                if (fluid) {
                    var id = recipe.fluidOutputs().get(i).fluidId();
                    output.appendTooltip(FluidTooltip.temperature(new FluidStack(BuiltInRegistries.FLUID.get(id), 1)));
                }
            }
        }
    }
}
