package dev.spacedcore.client;

import dev.spacedcore.rocket.RocketItemLoaderMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class RocketItemLoaderScreen extends AbstractContainerScreen<RocketItemLoaderMenu> {
    private Button toggleMode;

    public RocketItemLoaderScreen(RocketItemLoaderMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = menu.imageHeight();
    }

    @Override
    protected void init() {
        super.init();
        toggleMode = addRenderableWidget(Button.builder(SpaceGui.mode(menu.loading()), button -> {
            if (minecraft != null && minecraft.gameMode != null) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0);
            }
        }).bounds(leftPos + 8, topPos + menu.playerInventoryStartY() - 37, imageWidth - 16, 20).build());
        toggleMode.active = minecraft.player != null && !minecraft.player.isSpectator();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        toggleMode.active = minecraft.player != null && !minecraft.player.isSpectator();
        toggleMode.setMessage(SpaceGui.mode(menu.loading()));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        SpaceGui.panel(graphics, menu, leftPos, topPos, imageWidth, imageHeight);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        Component heading = menu.loading() ? title : Component.translatable("gui.orionstech.rocket.item_unloader");
        graphics.drawString(font, heading, 8, 7, SpaceGui.TEXT, false);
        SpaceGui.centered(graphics, font, Component.translatable("gui.spaced_core.rocket.loader_slots"), 17);
        var status = Component.translatable(menu.hasTarget() ? "gui.spaced_core.rocket.status.ready" : "gui.spaced_core.rocket.no_target");
        SpaceGui.loaderStatus(graphics, font, status, menu.hasTarget(), toggleMode.getY() - topPos);
        graphics.drawString(font, playerInventoryTitle, 8, menu.playerInventoryStartY() - 12, SpaceGui.TEXT, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }
}
