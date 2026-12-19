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
        this.imageHeight = 128;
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
        this.coresBox.setMaxLength(7);
        this.coresBox.setFilter(value -> value.isEmpty() || value.chars().allMatch(Character::isDigit));
        this.coresBox.setValue(Integer.toString(this.lastSyncedCores));
        this.coresBox.setResponder(ignored -> {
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
        this.addRenderableWidget(Button.builder(
                        Component.translatable("screen.kmutliblock.parallel_hatch.apply"),
                        button -> this.applyCores()
                )
                .bounds(this.leftPos + 80, this.topPos + 82, 72, 20)
                .build(MachineGuiStyle.MachineButton::new));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        int synced = this.menu.configuredCores();
        if (synced != this.lastSyncedCores && !this.coresBox.isFocused()) {
            this.lastSyncedCores = synced;
            this.coresBox.setValue(Integer.toString(synced));
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == 257 || keyCode == 335) && this.coresBox.isFocused()) {
            this.applyCores();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void changeCores(int buttonId) {
        if (this.minecraft == null || this.minecraft.gameMode == null) {
            return;
        }
        this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, buttonId);
        int local = buttonId == ParallelHatchMenu.BUTTON_DECREASE
                ? this.lastSyncedCores - 1
                : this.lastSyncedCores + 1;
        local = Math.max(1, Math.min(this.menu.maxCores(), local));
        this.lastSyncedCores = local;
        this.coresBox.setValue(Integer.toString(local));
    }

    private void applyCores() {
        if (this.minecraft == null || this.minecraft.gameMode == null) {
            return;
        }
        int value;
        try {
            long parsed = Long.parseLong(this.coresBox.getValue());
            value = (int) Math.max(1L, Math.min(this.menu.maxCores(), parsed));
        } catch (NumberFormatException exception) {
            value = 1;
        }
        this.lastSyncedCores = value;
        this.coresBox.setValue(Integer.toString(value));
        this.minecraft.gameMode.handleInventoryButtonClick(
                this.menu.containerId,
                ParallelHatchMenu.BUTTON_SET_BASE + value
        );
        this.setFocused(null);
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
