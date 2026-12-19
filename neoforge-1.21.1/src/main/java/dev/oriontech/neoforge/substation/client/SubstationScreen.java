package dev.oriontech.neoforge.substation.client;

import dev.oriontech.neoforge.substation.menu.SubstationMenu;
import dev.oriontech.neoforge.client.MultiblockTerminal;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * Client screen for the substation controller.
 */
public final class SubstationScreen extends AbstractContainerScreen<SubstationMenu> {
    private Button enabledButton;

    public SubstationScreen(SubstationMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 300;
        this.imageHeight = 190;
    }

    @Override
    protected void init() {
        super.init();
        this.enabledButton = this.addRenderableWidget(
                Button.builder(this.enabledButtonLabel(), ignored -> this.clickServerButton(SubstationMenu.BUTTON_TOGGLE_ENABLED))
                        .bounds(leftPos + 16, topPos + imageHeight - 36, imageWidth - 32, 20)
                        .build()
        );
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (this.enabledButton != null) {
            this.enabledButton.setMessage(this.enabledButtonLabel());
        }
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        MultiblockTerminal.panel(guiGraphics, this.leftPos, this.topPos, this.imageWidth, this.imageHeight);
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        MultiblockTerminal.title(guiGraphics, font, title);
        Component status = Component.translatable(menu.isMultiblockFormed()
                ? "status.orionstech.substation.formatted" : "status.orionstech.substation.incomplete");
        int y = line(guiGraphics, 36, Component.translatable("screen.orionstech.substation.structure", status));
        y = line(guiGraphics, y, Component.translatable("screen.orionstech.substation.io", menu.inputCount(), menu.outputCount()));
        if (!menu.isTransformer()) {
            y = line(guiGraphics, y, Component.translatable("screen.orionstech.substation.input_rate", formatLong(menu.inputPerSecond())));
        }
        y = line(guiGraphics, y, Component.translatable("screen.orionstech.substation.output_rate", formatLong(menu.outputPerSecond())));
        if (menu.isTransformer()) {
            line(guiGraphics, y, Component.translatable("screen.orionstech.active_transformer.requirements"));
            return;
        }
        y = line(guiGraphics, y, Component.translatable("screen.orionstech.substation.energy",
                formatLong(menu.storedEnergy()), formatLong(menu.capacity())));
        y = line(guiGraphics, y, Component.translatable("screen.orionstech.substation.batteries", menu.batteryCount()));
        y = line(guiGraphics, y, Component.translatable("screen.orionstech.substation.state", Component.translatable(menu.isEnabled()
                ? "status.orionstech.substation.enabled" : "status.orionstech.substation.disabled"), menu.fuseCount()));
        y = line(guiGraphics, y, Component.translatable("screen.orionstech.substation.leakage", formatLong(menu.leakage())));
        if (menu.isOverCapacity()) line(guiGraphics, y, Component.translatable("screen.orionstech.substation.over_capacity"));
    }

    private int line(GuiGraphics graphics, int y, Component message) {
        for (var row : font.split(message, imageWidth - 32)) {
            graphics.drawString(font, row, 16, y, MultiblockTerminal.TEXT, false);
            y += font.lineHeight + 1;
        }
        return y + 2;
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTooltip(guiGraphics, mouseX, mouseY);
    }

    private static String formatLong(long value) {
        return String.format("%,d", value);
    }

    private Component enabledButtonLabel() {
        return Component.translatable(this.menu.isEnabled()
                ? "button.orionstech.substation.turn_off"
                : "button.orionstech.substation.turn_on");
    }

    private void clickServerButton(int id) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, id);
        }
    }
}
