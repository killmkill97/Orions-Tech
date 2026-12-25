package dev.spacedcore.client;

import dev.oriontech.neoforge.client.FluidTankScreen;
import dev.oriontech.neoforge.client.ModGuiStyle;
import dev.oriontech.neoforge.client.MultiblockTerminal;
import dev.oriontech.neoforge.client.SlotFilterClient;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.neoforged.neoforge.fluids.FluidStack;

final class SpaceGui {
    static final int TEXT = MultiblockTerminal.TITLE;

    private SpaceGui() {}

    static void panel(GuiGraphics g, AbstractContainerMenu menu, int x, int y, int width, int height) {
        ModGuiStyle.panel(g, x, y, width, height);
        for (var slot : menu.slots) {
            if (slot.isActive()) ModGuiStyle.slot(g, x + slot.x, y + slot.y);
        }
    }

    static void fluidSlot(GuiGraphics g, int x, int y, FluidStack stack, boolean filter, boolean hovered) {
        ModGuiStyle.fluidSlot(g, x, y);
        if (!stack.isEmpty()) {
            FluidTankScreen.drawFluid(g, stack, x + 1, y + 1, 14, 14, 1F, filter ? 0.48F : 1F);
            if (filter) SlotFilterClient.outline(g, x, y, 2, false);
        }
        if (hovered) g.fill(x, y, x + 16, y + 16, 0x66FFFFFF);
    }

    static void centered(GuiGraphics g, Font font, Component text, int y) {
        String label = font.plainSubstrByWidth(text.getString(), 160);
        g.drawString(font, label, 88 - font.width(label) / 2, y, TEXT, false);
    }

    static Component amount(FluidStack fluid, long capacity) {
        return Component.translatable("screen.orionstech.tank.amount",
                String.format(Locale.ROOT, "%,d", fluid.getAmount()), String.format(Locale.ROOT, "%,d", capacity));
    }

    static void tankLabels(GuiGraphics g, Font font, FluidStack fluid, long capacity) {
        centered(g, font, Component.translatable("screen.orionstech.tank.fluid"), 17);
        centered(g, font, fluid.isEmpty() ? Component.translatable("screen.orionstech.tank.empty") : fluid.getHoverName(), 48);
        centered(g, font, amount(fluid, capacity), 59);
    }

    static Component mode(boolean loading) {
        return Component.translatable(loading ? "gui.spaced_core.rocket.loader_mode.load" : "gui.spaced_core.rocket.loader_mode.unload");
    }

    static void loaderStatus(GuiGraphics g, Font font, Component status, boolean ready, int buttonY) {
        var lines = font.split(status, 160);
        int y = buttonY - (lines.size() == 1 ? 15 : 20);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            var line = lines.get(i);
            g.drawString(font, line, 88 - font.width(line) / 2, y + i * 9, ready ? 0xFF185A30 : 0xFF833F1F, false);
        }
    }
}
