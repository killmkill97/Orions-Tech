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
        imageWidth = 360;
        imageHeight = menu.imageHeight();
    }

    @Override
    protected void init() {
        super.init();
        toggleMode = addRenderableWidget(Button.builder(Component.empty(), button -> {
            if (minecraft != null && minecraft.gameMode != null) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0);
            }
        }).bounds(leftPos + imageWidth - 112, topPos + 6, 104, 20).build());
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        toggleMode.setMessage(Component.translatable(menu.loading()
                ? "gui.spaced_core.rocket.loader_mode.load"
                : "gui.spaced_core.rocket.loader_mode.unload"));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF25282D);
        graphics.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, 0xFF15171B);
        graphics.fill(leftPos + 8, topPos + 29, leftPos + imageWidth - 8, topPos + 30, 0xFF545A64);
        for (int slot = 0; slot < menu.cargoSlotCount(); slot++) {
            int row = slot / 9;
            int column = slot % 9;
            drawSlot(graphics, leftPos + 8 + column * 18, topPos + 44 + row * 18);
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                drawSlot(graphics, leftPos + 8 + column * 18,
                        topPos + menu.playerInventoryStartY() + row * 18);
            }
        }
        for (int column = 0; column < 9; column++) {
            drawSlot(graphics, leftPos + 8 + column * 18,
                    topPos + menu.playerInventoryStartY() + 58);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 12, 12, 0xFFFFFF, false);
        graphics.drawString(font, Component.translatable("gui.spaced_core.rocket.loader_slots"), 12, 32, 0xD5D8DF, false);
        if (!menu.hasTarget()) {
            graphics.drawString(font, Component.translatable("gui.spaced_core.rocket.no_target"), 12, 50, 0x8D949E, false);
        }
        graphics.drawString(font, playerInventoryTitle, 12, menu.playerInventoryStartY() - 12, 0xBFC5CE, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    private static void drawSlot(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + 18, y + 18, 0xFF0B0D11);
        graphics.fill(x + 1, y + 1, x + 17, y + 17, 0xFF505761);
        graphics.fill(x + 2, y + 2, x + 16, y + 16, 0xFF1B1F26);
    }
}
