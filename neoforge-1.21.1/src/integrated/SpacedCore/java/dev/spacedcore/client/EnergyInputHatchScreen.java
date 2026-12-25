package dev.spacedcore.client;

import dev.oriontech.neoforge.client.MultiblockTerminal;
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
        MultiblockTerminal.panel(guiGraphics, leftPos, topPos, imageWidth, imageHeight);
        MultiblockTerminal.progress(guiGraphics, leftPos + 16, topPos + 39, imageWidth - 32,
                Math.round(menu.fillRatio() * 10000), 10000);
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        MultiblockTerminal.title(guiGraphics, font, title);
        guiGraphics.drawCenteredString(
                this.font,
                Component.translatable(
                        "screen.spaced_core.energy_input_hatch.energy",
                        formatEnergy(this.menu.storedEnergy()),
                        formatEnergy(this.menu.capacity())
                ),
                this.imageWidth / 2,
                68,
                MultiblockTerminal.TEXT
        );
        guiGraphics.drawCenteredString(
                this.font,
                Component.translatable(
                        "screen.spaced_core.energy_input_hatch.capacity",
                        formatEnergy(this.menu.capacity())
                ),
                this.imageWidth / 2,
                84,
                MultiblockTerminal.TEXT
        );
        guiGraphics.drawCenteredString(
                this.font,
                Component.translatable(this.menu.isBridge()
                        ? "screen.spaced_core.energy_input_hatch.bridge"
                        : "screen.spaced_core.energy_input_hatch.normal"),
                this.imageWidth / 2,
                98,
                MultiblockTerminal.TEXT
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
