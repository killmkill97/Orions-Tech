package dev.kmutliblock.client;

import dev.kmutliblock.menu.ParallelHatchMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class ParallelHatchScreen extends AbstractContainerScreen<ParallelHatchMenu> {
    private EditBox coresBox;
    private int lastSyncedCores;

    public ParallelHatchScreen(ParallelHatchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 232;
        this.imageHeight = 90;
        this.titleLabelX = 8;
        this.titleLabelY = 8;
        this.inventoryLabelY = 1000;
    }

    @Override
    protected void init() {
        super.init();
        this.lastSyncedCores = this.menu.configuredCores();
        this.coresBox = MachineGuiStyle.editBox(
                this.font,
                this.leftPos + 52,
                this.topPos + 52,
                128,
                20,
                Component.translatable("screen.kmutliblock.parallel_hatch.cores")
        );
        this.coresBox.setMaxLength(2);
        this.coresBox.setFilter(value -> value.isEmpty() || value.matches("[1-9][0-9]?") && Integer.parseInt(value) <= this.menu.maxCores());
        this.coresBox.setValue(Integer.toString(this.lastSyncedCores));
        this.coresBox.setResponder(value -> {
            if (!value.isEmpty()) this.setLimit(Integer.parseInt(value));
        });
        this.addRenderableWidget(this.coresBox);

        this.addRenderableWidget(Button.builder(
                        Component.literal("-"),
                        button -> this.changeCores(ParallelHatchMenu.BUTTON_DECREASE)
                )
                .bounds(this.leftPos + 22, this.topPos + 52, 24, 20)
                .build(MachineGuiStyle.MachineButton::new));
        this.addRenderableWidget(Button.builder(
                        Component.literal("+"),
                        button -> this.changeCores(ParallelHatchMenu.BUTTON_INCREASE)
                )
                .bounds(this.leftPos + 186, this.topPos + 52, 24, 20)
                .build(MachineGuiStyle.MachineButton::new));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        int synced = this.menu.configuredCores();
        if (!this.coresBox.isFocused() && !this.coresBox.getValue().equals(Integer.toString(synced))) {
            this.lastSyncedCores = synced;
            this.coresBox.setValue(Integer.toString(synced));
        }
    }

    private void changeCores(int buttonId) {
        int delta = buttonId == ParallelHatchMenu.BUTTON_DECREASE ? -1 : 1;
        this.coresBox.setValue(Integer.toString(Math.clamp(this.lastSyncedCores + delta, 1, this.menu.maxCores())));
    }

    private void setLimit(int value) {
        if (value < 1 || value == this.lastSyncedCores || this.minecraft == null || this.minecraft.gameMode == null) return;
        this.lastSyncedCores = value;
        this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, ParallelHatchMenu.BUTTON_SET_BASE + value);
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        MachineGuiStyle.panel(guiGraphics, this.leftPos, this.topPos, this.imageWidth, this.imageHeight);
        guiGraphics.fill(this.leftPos + 48, this.topPos + 48, this.leftPos + 184, this.topPos + 76, 0xFF101218);
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, MachineGuiStyle.TEXT_COLOR, false);
        guiGraphics.drawString(
                this.font,
                Component.translatable(
                        "screen.kmutliblock.parallel_hatch.maximum",
                        this.menu.maxCores()
                ),
                52,
                32,
                MachineGuiStyle.TEXT_COLOR,
                false
        );
    }
}
