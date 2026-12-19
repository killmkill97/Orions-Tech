package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.battery.TurboChargerBlockEntity;
import dev.oriontech.neoforge.battery.TurboChargerMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.capabilities.Capabilities;

public final class TurboChargerScreen extends AbstractContainerScreen<TurboChargerMenu> {
    public TurboChargerScreen(TurboChargerMenu menu, Inventory player, Component title) {
        super(menu, player, title);
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        ModGuiStyle.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        for (var slot : menu.slots) ModGuiStyle.slot(graphics, leftPos + slot.x, topPos + slot.y);
        var stack = menu.getSlot(0).getItem();
        var storage = stack.isEmpty() ? null : stack.getCapability(Capabilities.EnergyStorage.ITEM);
        int width = 128;
        int x = leftPos + (imageWidth - width) / 2;
        int y = topPos + 47;
        graphics.fill(x - 1, y - 1, x + width + 1, y + 6, ModGuiStyle.SLOT_BORDER);
        graphics.fill(x, y, x + width, y + 5, ModGuiStyle.SLOT_BACKGROUND);
        if (storage != null && storage.getMaxEnergyStored() > 0) {
            int filled = (int) Math.clamp((long) width * storage.getEnergyStored() / storage.getMaxEnergyStored(), 0L, width);
            graphics.fill(x, y, x + filled, y + 5, 0xFF48BBE6);
        }
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        int amps = TurboChargerBlockEntity.AMPS;
        String limit = menu.powerLimit() / amps + " V × " + amps + " A = " + menu.powerLimit() + " W";
        graphics.drawString(font, limit, (imageWidth - font.width(limit)) / 2, 57, 0xFF404040, false);
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }
}
