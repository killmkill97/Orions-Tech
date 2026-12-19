package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.grid.OvercurrentFuse;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class OvercurrentFuseScreen extends AbstractContainerScreen<OvercurrentFuse.Menu> {
    public OvercurrentFuseScreen(OvercurrentFuse.Menu menu, Inventory player, Component title) {
        super(menu, player, title);
        imageHeight = menu.inventoryY + 82;
        inventoryLabelY = menu.inventoryY - 12;
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        ModGuiStyle.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        for (var slot : menu.slots) ModGuiStyle.slot(graphics, leftPos + slot.x, topPos + slot.y);
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }
}
