package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.superstorage.SuperChestMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;
import java.util.Locale;

public final class SuperChestScreen extends AbstractContainerScreen<SuperChestMenu> {
    private Button voidModeButton;
    public SuperChestScreen(SuperChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 198;
        inventoryLabelX = 8;
        inventoryLabelY = 84;
    }

    @Override protected void init() {
        super.init();
        voidModeButton = addRenderableWidget(Button.builder(voidModeLabel(), button ->
                        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0))
                .bounds(leftPos + 46, topPos + 176, 84, 18)
                .tooltip(Tooltip.create(Component.translatable("gui.orionstech.super_storage.void_mode_item_hint")))
                .build());
    }

    private Component voidModeLabel() {
        return Component.translatable("gui.orionstech.super_storage.void_mode",
                Component.translatable(menu.voidMode() ? "gui.orionstech.super_storage.enabled" : "gui.orionstech.super_storage.disabled"));
    }

    @Override protected void containerTick() {
        super.containerTick();
        if (voidModeButton != null) voidModeButton.setMessage(voidModeLabel());
    }

    private boolean hoveringStorageSlot(double mouseX, double mouseY) {
        int x = leftPos + 80;
        int y = topPos + 35;
        return mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16;
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        ModGuiStyle.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        for (var slot : menu.slots) ModGuiStyle.slot(graphics, leftPos + slot.x, topPos + slot.y);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 8, 7, 0xFF404040, false);
        graphics.drawCenteredString(font, Component.translatable("gui.orionstech.super_storage.item"), 88, 20, 0xFF404040);
        graphics.drawCenteredString(font, Component.translatable("gui.orionstech.super_storage.item_amount",
                String.format(Locale.ROOT, "%,d", menu.storedCount()), String.format(Locale.ROOT, "%,d", menu.capacity())),
                88, 62, 0xFF404040);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFF404040, false);
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (hoveringStorageSlot(mouseX, mouseY)) {
            if (SlotFilterClient.showsEmptyTooltip(this, menu.getSlot(0))) return;
            var item = menu.storedItem();
            if (item.isEmpty()) graphics.renderComponentTooltip(font,
                    List.of(Component.translatable("gui.orionstech.super_storage.empty")), mouseX, mouseY);
            else graphics.renderComponentTooltip(font, List.of(item.getHoverName(),
                    Component.translatable("gui.orionstech.super_storage.item_amount",
                            String.format(Locale.ROOT, "%,d", menu.storedCount()), String.format(Locale.ROOT, "%,d", menu.capacity()))),
                    mouseX, mouseY);
        } else renderTooltip(graphics, mouseX, mouseY);
    }
}
