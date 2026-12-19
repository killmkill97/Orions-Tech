package dev.oriontech.neoforge.client;

import net.minecraft.client.gui.GuiGraphics;

/** 모든 Orion's Tech GUI가 공유하는 색상과 2픽셀 테두리. */
public final class ModGuiStyle {
    public static final int BORDER = 0xFF000000;
    public static final int BACKGROUND = 0xFFC6C6C6;
    public static final int BORDER_WIDTH = 2;
    public static final int SLOT_BORDER = 0xFF373737;
    public static final int SLOT_BACKGROUND = 0xFF8b8b8b;
    public static final int FLUID_SLOT_BACKGROUND = 0xFF57878c;

    private ModGuiStyle() {}

    /** x/y는 아이콘 위치이며 테두리를 포함한 크기는 18×18이다. */
    public static void slot(GuiGraphics graphics, int x, int y) {
        slot(graphics, x, y, SLOT_BACKGROUND);
    }

    public static void fluidSlot(GuiGraphics graphics, int x, int y) {
        slot(graphics, x, y, FLUID_SLOT_BACKGROUND);
    }

    private static void slot(GuiGraphics graphics, int x, int y, int background) {
        graphics.fill(x - 1, y - 1, x + 17, y + 17, SLOT_BORDER);
        graphics.fill(x, y, x + 16, y + 16, background);
    }

    public static void panel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, BORDER);
        graphics.fill(x + BORDER_WIDTH, y + BORDER_WIDTH,
                x + width - BORDER_WIDTH, y + height - BORDER_WIDTH, BACKGROUND);
    }
}
