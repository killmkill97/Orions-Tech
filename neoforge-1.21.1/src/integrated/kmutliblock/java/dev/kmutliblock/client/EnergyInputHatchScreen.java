package dev.kmutliblock.client;

import dev.kmutliblock.menu.EnergyInputHatchMenu;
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
        MachineGuiStyle.panel(guiGraphics, this.leftPos, this.topPos, this.imageWidth, this.imageHeight);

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
        guiGraphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, MachineGuiStyle.TEXT_COLOR, false);
        MachineGuiStyle.centeredText(guiGraphics,
                this.font,
                Component.translatable(
                        "screen.kmutliblock.energy_input_hatch.energy",
                        formatEnergy(this.menu.storedEnergy()),
                        formatEnergy(this.menu.capacity())
                ),
                this.imageWidth / 2,
                68,
                MachineGuiStyle.TEXT_COLOR
        );
        MachineGuiStyle.centeredText(guiGraphics,
                this.font,
                Component.translatable(
                        "screen.kmutliblock.energy_input_hatch.tier",
                        this.menu.tier().shortName()
                ),
                this.imageWidth / 2,
                84,
                MachineGuiStyle.TEXT_COLOR
        );
        MachineGuiStyle.centeredText(guiGraphics,
                this.font,
                this.menu.outputAmps() > 0
                        ? Component.translatable("screen.orionstech.energy_output_hatch.rate", this.menu.tier().voltage(), this.menu.outputAmps())
                        : Component.translatable(this.menu.isBridge()
                        ? "screen.kmutliblock.energy_input_hatch.bridge"
                        : "screen.kmutliblock.energy_input_hatch.normal"),
                this.imageWidth / 2,
                98,
                MachineGuiStyle.TEXT_COLOR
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
