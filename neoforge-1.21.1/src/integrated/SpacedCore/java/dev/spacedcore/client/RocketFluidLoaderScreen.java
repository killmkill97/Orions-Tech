package dev.spacedcore.client;

import dev.oriontech.neoforge.client.FluidTooltip;
import dev.spacedcore.rocket.RocketFlight;
import dev.spacedcore.rocket.RocketFluidLoaderMenu;
import dev.spacedcore.rocket.RocketStructure;
import java.util.ArrayList;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class RocketFluidLoaderScreen extends AbstractContainerScreen<RocketFluidLoaderMenu> {
    private static final int TANK_X = 80, TANK_Y = 28;
    private Button mode;

    public RocketFluidLoaderScreen(RocketFluidLoaderMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = RocketFluidLoaderMenu.INVENTORY_Y + 83;
        inventoryLabelY = RocketFluidLoaderMenu.INVENTORY_Y - 12;
    }

    @Override protected void init() {
        super.init();
        topPos = Math.max(0, Math.min(topPos, height - imageHeight - 24));
        mode = addRenderableWidget(Button.builder(SpaceGui.mode(menu.loading()), b -> send(RocketFluidLoaderMenu.TOGGLE_MODE))
                .bounds(leftPos + 8, topPos + 91, imageWidth - 16, 20).build());
        mode.active = editable();
    }

    private boolean editable() {
        return minecraft.player != null && !minecraft.player.isSpectator() && minecraft.gameMode != null;
    }

    private void send(int action) {
        if (editable()) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    @Override protected void containerTick() {
        super.containerTick();
        mode.active = editable();
        mode.setMessage(SpaceGui.mode(menu.loading()));
    }

    private boolean overTank(double x, double y) {
        return !menu.energyLoader() && isHovering(TANK_X, TANK_Y, 16, 16, x, y);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if ((button == 0 || button == 1) && overTank(x, y)) {
            send(RocketFluidLoaderMenu.TRANSFER);
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        SpaceGui.panel(g, menu, leftPos, topPos, imageWidth, imageHeight);
        if (!menu.energyLoader()) SpaceGui.fluidSlot(g, leftPos + TANK_X, topPos + TANK_Y, menu.fluid(), false, overTank(mouseX, mouseY));
    }

    private Component status() {
        if (menu.status() == RocketStructure.Status.READY && !menu.docked()) {
            return Component.translatable("gui.spaced_core.rocket.no_target");
        }
        return Component.translatable("gui.spaced_core.rocket.status." + menu.status().name().toLowerCase(Locale.ROOT));
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        Component heading = menu.energyLoader() || menu.loading() ? title : Component.translatable(menu.fluidLoader()
                ? "gui.orionstech.rocket.fluid_unloader" : menu.oxidizerLoader()
                ? "gui.orionstech.rocket.oxidizer_unloader" : "gui.orionstech.rocket.fuel_unloader");
        g.drawString(font, heading, 8, 7, SpaceGui.TEXT, false);
        if (menu.energyLoader()) {
            for (int i = 0; i < 2; i++) {
                String line = (i == 0 ? "" : "/ ") + menu.energy(i == 1) + " FE";
                g.drawString(font, line, (imageWidth - font.width(line)) / 2, 30 + i * 14, SpaceGui.TEXT, false);
            }
        } else SpaceGui.tankLabels(g, font, menu.fluid(), RocketFlight.LOADER_CAPACITY);
        SpaceGui.loaderStatus(g, font, status(), menu.docked(), mode.getY() - topPos);
        g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, SpaceGui.TEXT, false);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (overTank(mouseX, mouseY)) {
            var fluid = menu.fluid();
            var lines = new ArrayList<Component>();
            lines.add(fluid.isEmpty() ? Component.translatable("screen.orionstech.tank.empty") : fluid.getHoverName());
            lines.add(SpaceGui.amount(fluid, RocketFlight.LOADER_CAPACITY));
            FluidTooltip.append(lines, fluid);
            lines.add(Component.translatable("screen.orionstech.tank.container_hint"));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
        } else if (isHovering(8, 71, 160, 18, mouseX, mouseY) && font.split(status(), 160).size() > 2) {
            g.renderTooltip(font, status(), mouseX, mouseY);
        } else renderTooltip(g, mouseX, mouseY);
    }
}
