package dev.oriontech.neoforge.client;

import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Shared controller display. Coordinates are in GUI pixels. */
public final class MultiblockTerminal {
    public static final int TEXT = 0xFFD0D0D0;
    public static final int TITLE = 0xFF404040;

    private MultiblockTerminal() {}

    public static void panel(GuiGraphics graphics, int x, int y, int width, int height) {
        panel(graphics, x, y, width, height, height - 8);
    }

    public static void panel(GuiGraphics graphics, int x, int y, int width, int height, int terminalBottom) {
        ModGuiStyle.panel(graphics, x, y, width, height);
        graphics.fill(x + 8, y + 26, x + width - 8, y + terminalBottom, ModGuiStyle.BORDER);
    }

    public static void title(GuiGraphics graphics, Font font, Component title) {
        graphics.drawString(font, title, 10, 10, TITLE, false);
    }

    public static void formation(GuiGraphics graphics, Font font, boolean formed) {
        var label = Component.translatable("screen.orionstech.ebf.formation")
                .append(Component.translatable(formed ? "screen.orionstech.ebf.formed" : "screen.orionstech.ebf.unformed"));
        graphics.drawString(font, label, 16, 36, TEXT, false);
    }

    public static void progress(GuiGraphics graphics, int x, int y, int width, int progress, int duration) {
        graphics.fill(x, y, x + width, y + 14, 0xFF38434B);
        graphics.fill(x + 2, y + 2, x + width - 2, y + 12, 0xFF111820);
        if (duration <= 0) return;
        int filled = (int) ((long) (width - 4) * Math.clamp(progress, 0, duration) / duration);
        if (filled > 0) graphics.fill(x + 2, y + 2, x + 2 + filled, y + 12, 0xFF55BCE8);
    }

    public static String seconds(long ticks) {
        return String.format(Locale.ROOT, "%.2f", ticks / 20.0);
    }
}
