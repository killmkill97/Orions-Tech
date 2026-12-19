package dev.kmutliblock.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Shared palette for machine status and hatch screens. */
final class MachineGuiStyle {
    static final int TEXT_COLOR = 0xFF3C3C3C;
    private MachineGuiStyle() { }

    static void centeredText(GuiGraphics graphics, Font font, Component text, int x, int y, int color) {
        graphics.drawString(font, text, x - font.width(text) / 2, y, TEXT_COLOR, false);
    }

    static EditBox editBox(Font font, int x, int y, int width, int height, Component message) {
        return editBox(font, x, y, width, height, message, false);
    }

    static EditBox centeredEditBox(Font font, int x, int y, int width, int height, Component message) {
        return editBox(font, x, y, width, height, message, true);
    }

    private static EditBox editBox(
            Font font,
            int x,
            int y,
            int width,
            int height,
            Component message,
            boolean centerTextVertically
    ) {
        EditBox box = new EditBox(font, x, y, width, height, message) {
            @Override
            public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                graphics.fill(getX() - 1, getY() - 1, getX() + getWidth() + 1, getY() + getHeight() + 1, 0xFF373737);
                graphics.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), 0xFFC6C6C6);
                int originalY = getY();
                if (centerTextVertically) {
                    setY(originalY + Math.max(0, (getHeight() - font.lineHeight) / 2));
                }
                try {
                    super.renderWidget(graphics, mouseX, mouseY, partialTick);
                } finally {
                    setY(originalY);
                }
            }
        };
        box.setBordered(false);
        box.setTextColor(TEXT_COLOR);
        box.setTextColorUneditable(TEXT_COLOR);
        box.setTextShadow(false);
        return box;
    }

    static final class MachineButton extends Button {
        MachineButton(Button.Builder builder) { super(builder); }

        @Override
        public void renderString(GuiGraphics graphics, Font font, int color) {
            centeredText(graphics, font, getMessage(), getX() + getWidth() / 2,
                    getY() + (getHeight() - font.lineHeight) / 2, TEXT_COLOR);
        }
    }

    static void panel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, 0xFF000000);
        graphics.fill(x + 2, y + 2, x + width - 2, y + height - 2, 0xFFC6C6C6);
    }

    static void slots(GuiGraphics graphics, AbstractContainerMenu menu, int left, int top) {
        for (var slot : menu.slots) {
            if (!slot.isActive()) continue;
            int x = left + slot.x, y = top + slot.y;
            graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF373737);
            graphics.fill(x, y, x + 16, y + 16, 0xFF8B8B8B);
        }
    }
}
