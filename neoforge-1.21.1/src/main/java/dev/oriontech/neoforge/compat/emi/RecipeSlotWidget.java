package dev.oriontech.neoforge.compat.emi;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.widget.SlotWidget;
import dev.oriontech.neoforge.client.ModGuiStyle;
import net.minecraft.client.gui.GuiGraphics;

/** EMI owns the 18×18 hitbox. ModGuiStyle takes the origin of the 16×16 icon inside it. */
final class RecipeSlotWidget extends SlotWidget {
    private final boolean fluid;

    RecipeSlotWidget(EmiIngredient ingredient, int x, int y, boolean fluid) {
        super(ingredient, x, y);
        this.fluid = fluid;
    }

    @Override public void drawBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        var bounds = getBounds();
        if (fluid) ModGuiStyle.fluidSlot(graphics, bounds.x() + 1, bounds.y() + 1);
        else ModGuiStyle.slot(graphics, bounds.x() + 1, bounds.y() + 1);
    }
}
