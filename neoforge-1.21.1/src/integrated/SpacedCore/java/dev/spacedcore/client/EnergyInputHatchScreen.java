package dev.spacedcore.client;

import dev.spacedcore.menu.EnergyInputHatchMenu;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Small read-only gauge screen for energy input hatches. */
public final class EnergyInputHatchScreen extends AbstractContainerScreen<EnergyInputHatchMenu> {
    public EnergyInputHatchScreen(EnergyInputHatchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 122;
        this.titleLabelX = 8;
        this.titleLabelY = 8;
        this.inventoryLabelY = 10_000;
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        guiGraphics.fill(
                this.leftPos,
                this.topPos,
                this.leftPos + this.imageWidth,
                this.topPos + this.imageHeight,
                0xEE171A20
        );
        guiGraphics.fill(
                this.leftPos + 4,
                this.topPos + 4,
                this.leftPos + this.imageWidth - 4,
                this.topPos + this.imageHeight - 4,
                0xFF2B3038
        );

        int barX = this.leftPos + 22;
        int barY = this.topPos + 48;
        int barWidth = 132;
        int barHeight = 14;
        guiGraphics.fill(barX - 2, barY - 2, barX + barWidth + 2, barY + barHeight + 2, 0xFF090B10);
        guiGraphics.fill(barX, barY, barX + barWidth, barY + barHeight, 0xFF111720);

        int filled = Math.round(barWidth * this.menu.fillRatio());
        if (filled > 0) {
            guiGraphics.fill(barX, barY, barX + filled, barY + barHeight, 0xFF70C8FF);
            guiGraphics.fill(barX, barY, barX + filled, barY + 3, 0xFFB8F2FF);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xFFFFFF, false);
        guiGraphics.drawCenteredString(
                this.font,
                Component.translatable(
                        "screen.spaced_core.energy_input_hatch.energy",
                        formatEnergy(this.menu.storedEnergy()),
                        formatEnergy(this.menu.capacity())
                ),
                this.imageWidth / 2,
                68,
                0x70C8FF
        );
        guiGraphics.drawCenteredString(
                this.font,
                Component.translatable(
                        "screen.spaced_core.energy_input_hatch.capacity",
                        formatEnergy(this.menu.capacity())
                ),
                this.imageWidth / 2,
                84,
                0xE8D36A
        );
        guiGraphics.drawCenteredString(
                this.font,
                Component.translatable(this.menu.isBridge()
                        ? "screen.spaced_core.energy_input_hatch.bridge"
                        : "screen.spaced_core.energy_input_hatch.normal"),
                this.imageWidth / 2,
                98,
                0xA8ADB8
        );
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTooltip(guiGraphics, mouseX, mouseY);
    }

    private static String formatEnergy(long value) {
        return String.format(Locale.ROOT, "%,d FE", Math.max(0L, value));
    }
}
