package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.logistics.LongDistanceTerminalMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class LongDistanceTerminalScreen extends AbstractContainerScreen<LongDistanceTerminalMenu> {
    private Button unlink;

    public LongDistanceTerminalScreen(LongDistanceTerminalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title); imageWidth = menu.integrated() ? 264 : 220; imageHeight = menu.integrated() ? 136 : 112;
    }
    @Override protected void init() {
        super.init();
        if (menu.integrated()) {
            unlink = addRenderableWidget(Button.builder(Component.translatable("screen.orionstech.long_distance.unlink"),
                    button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, LongDistanceTerminalMenu.UNLINK))
                    .bounds(leftPos + 10, topPos + 107, imageWidth - 20, 20).build());
            unlink.active = menu.hasPeer();
        }
    }

    @Override protected void containerTick() {
        super.containerTick();
        if (unlink != null) unlink.active = menu.hasPeer();
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        ModGuiStyle.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
    }
    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 10, 9, 0xFF202020, false);
        graphics.drawString(font, Component.translatable("screen.orionstech.long_distance.status"), 10, 31, 0xFF404040, false);
        int status = menu.value(6) == 0 ? menu.value(0) : 7 + menu.value(6);
        var state = Component.translatable("screen.orionstech.long_distance.state." + status);
        graphics.drawString(font, state, 104, 31, status == 4 ? 0xFF237A3B : 0xFF8A3B31, false);
        if (menu.hasPeer()) {
            graphics.drawString(font, Component.translatable("screen.orionstech.long_distance.peer",
                    menu.value(1), menu.value(2), menu.value(3)), 10, 51, 0xFF303030, false);
            graphics.drawString(font, Component.translatable("screen.orionstech.long_distance.distance", menu.value(4)), 10, 70, 0xFF303030, false);
        }
        if (menu.integrated() && !menu.hasPeer()) {
            graphics.drawString(font, Component.translatable("screen.orionstech.long_distance.hint"), 10, 51, 0xFF303030, false);
            graphics.drawString(font, Component.translatable("screen.orionstech.long_distance.hint2"), 10, 70, 0xFF303030, false);
        }
        graphics.drawString(font, Component.translatable("screen.orionstech.long_distance.nodes", menu.value(5)), 10, 91, 0xFF666666, false);
    }
    @Override public boolean isPauseScreen() { return false; }
}
