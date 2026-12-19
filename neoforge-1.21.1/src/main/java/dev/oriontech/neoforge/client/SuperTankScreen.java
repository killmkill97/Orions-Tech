package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.superstorage.SuperTankMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.List;

public final class SuperTankScreen extends AbstractContainerScreen<SuperTankMenu> {
    private Button voidModeButton, unitButton;
    public SuperTankScreen(SuperTankMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 198;
        inventoryLabelX = 8;
        inventoryLabelY = 84;
    }

    @Override protected void init() {
        super.init();
        voidModeButton = addRenderableWidget(Button.builder(voidModeLabel(), button ->
                        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 3))
                .bounds(leftPos + 8, topPos + 176, 84, 18)
                .tooltip(Tooltip.create(Component.translatable("gui.orionstech.super_storage.void_mode_fluid_hint")))
                .build());
        unitButton = addRenderableWidget(Button.builder(unitLabel(), button ->
                        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 4))
                .bounds(leftPos + 96, topPos + 176, 72, 18)
                .tooltip(Tooltip.create(Component.translatable("gui.orionstech.super_storage.unit_hint")))
                .build());
    }

    private Component unitLabel() {
        return Component.translatable("gui.orionstech.super_storage.unit", SuperStorageLabel.unit(menu.displayBuckets()));
    }

    private Component fluidAmount() {
        boolean buckets = menu.displayBuckets();
        return Component.translatable("gui.orionstech.super_storage.fluid_amount",
                SuperStorageLabel.number(menu.amount(), buckets), SuperStorageLabel.number(menu.capacity(), buckets),
                SuperStorageLabel.unit(buckets));
    }

    private Component voidModeLabel() {
        return Component.translatable("gui.orionstech.super_storage.void_mode",
                Component.translatable(menu.voidMode() ? "gui.orionstech.super_storage.enabled" : "gui.orionstech.super_storage.disabled"));
    }

    @Override protected void containerTick() {
        super.containerTick();
        if (voidModeButton != null) voidModeButton.setMessage(voidModeLabel());
        if (unitButton != null) unitButton.setMessage(unitLabel());
    }

    private int fluidX() { return leftPos + 80; }
    private int fluidY() { return topPos + 28; }
    private boolean hoveringFluid(double x, double y) {
        return x >= fluidX() && x < fluidX() + 16 && y >= fluidY() && y < fluidY() + 16;
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if ((button == 0 || button == 1) && hoveringFluid(mouseX, mouseY)) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 2);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        ModGuiStyle.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        for (var slot : menu.slots) ModGuiStyle.slot(graphics, leftPos + slot.x, topPos + slot.y);
        ModGuiStyle.fluidSlot(graphics, fluidX(), fluidY());
        FluidStack fluid = menu.fluid();
        float fill = menu.capacity() <= 0 ? 0 : menu.amount() / (float)menu.capacity();
        FluidTankScreen.drawFluid(graphics, fluid, fluidX() + 1, fluidY() + 1, 14, 14, fill);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 8, 7, 0xFF404040, false);
        graphics.drawCenteredString(font, Component.translatable("gui.orionstech.super_storage.fluid"), 88, 17, 0xFF404040);
        FluidStack fluid = menu.fluid();
        String name = fluid.isEmpty() ? Component.translatable("gui.orionstech.super_storage.empty").getString()
                : font.plainSubstrByWidth(fluid.getHoverName().getString(), 158);
        graphics.drawCenteredString(font, name, 88, 50, 0xFF404040);
        graphics.drawCenteredString(font, fluidAmount(), 88, 63, 0xFF404040);
        graphics.drawCenteredString(font, Component.translatable("gui.orionstech.super_storage.transfer_hint"), 88, 75, 0xFF404040);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFF404040, false);
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (hoveringFluid(mouseX, mouseY)) {
            FluidStack fluid = menu.fluid();
            var name = fluid.isEmpty() ? Component.translatable("gui.orionstech.super_storage.empty") : fluid.getHoverName();
            graphics.renderComponentTooltip(font, FluidSlotFilterClient.tooltip(this, 0, List.of(name,
                    fluidAmount(),
                    Component.translatable("gui.orionstech.super_storage.transfer_hint"))), mouseX, mouseY);
        } else renderTooltip(graphics, mouseX, mouseY);
    }
}
