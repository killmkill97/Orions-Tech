package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.turbine.LargeRotorItem;
import dev.oriontech.neoforge.turbine.RotorHolderMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class RotorHolderScreen extends AbstractContainerScreen<RotorHolderMenu> {
    public RotorHolderScreen(RotorHolderMenu menu, Inventory player, Component title) {
        super(menu, player, title);
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        ModGuiStyle.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        for (var slot : menu.slots) ModGuiStyle.slot(graphics, leftPos + slot.x, topPos + slot.y);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        var rotor = menu.getSlot(0).getItem();
        if (rotor.isEmpty()) return;
        var time = menu.locked() ? Component.translatable("gui.orionstech.large_gas_turbine.locked")
                : LargeRotorItem.remainingTimeText(rotor);
        graphics.drawString(font, time, (imageWidth - font.width(time)) / 2, 51, 0xFF404040, false);
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }
}
