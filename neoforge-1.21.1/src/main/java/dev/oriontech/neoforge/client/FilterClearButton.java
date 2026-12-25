package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.filter.FilterPackets;
import dev.oriontech.neoforge.hatch.HatchAutomation;
import dev.oriontech.neoforge.itempipe.RobotArmMenu;
import dev.oriontech.neoforge.trash.TrashMenu;
import dev.spacedcore.menu.FluidHatchMenu;
import dev.spacedcore.menu.FluidTankMenu;
import dev.spacedcore.rocket.RocketMenu;
import dev.spacedcore.snet.MissionMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.neoforged.neoforge.network.PacketDistributor;

/** One confirmation per continuous hover, shared by slot filters and dedicated filter editors. */
final class FilterClearButton {
    private static AbstractContainerScreen<?> confirming;

    private FilterClearButton() {}

    private static int menuAction(AbstractContainerScreen<?> screen) {
        return switch (screen.getMenu()) {
            case TrashMenu ignored -> TrashMenu.CLEAR_FILTERS;
            case RobotArmMenu ignored when screen instanceof RobotArmScreen arm && arm.showingFilters()
                    -> RobotArmMenu.CLEAR_FILTERS;
            case FluidTankMenu ignored -> FluidTankMenu.BUTTON_CLEAR_FILTER;
            case FluidHatchMenu hatch when hatch.isOutputHatch() -> FluidHatchMenu.BUTTON_CLEAR_FILTER;
            case RocketMenu rocket when rocket.fluidTankGroupCount() > 0 -> RocketMenu.CLEAR_FILTERS;
            case MissionMenu mission when mission.view() != null && mission.view().tab() == 3 -> MissionMenu.CLEAR_FILTERS;
            default -> -1;
        };
    }

    static ScreenRectangle bounds(AbstractContainerScreen<?> screen) {
        if (SlotFilterClient.readOnly()) return null;
        boolean lock = SlotFilterClient.supported(screen);
        if (!lock && !(screen instanceof MeDeviceScreen me && me.showingFilters())
                && !(screen instanceof CausalIsolatorScreen) && menuAction(screen) < 0) return null;
        int left = screen.getGuiLeft(), top = screen.getGuiTop();
        int y = SlotFilterClient.buttonY(screen);
        // Wide screens can leave less than one button of margin at large GUI scales.
        if (left < 28) {
            if (screen instanceof RobotArmScreen) return new ScreenRectangle(left + 14, top + 46, 24, 24);
            if (screen.getMenu() instanceof MissionMenu) return new ScreenRectangle(left + 44, top + 164, 24, 24);
            if (screen.getMenu() instanceof RocketMenu) return new ScreenRectangle(Math.min(screen.width - 25, left + 326), top + 3, 24, 24);
        }
        // Leave the full height of the voltage dropdown available below the lock.
        if (screen instanceof VoltageMachineScreen<?> && left >= 54)
            return new ScreenRectangle(left - 54, y, 24, 24);
        int offset = screen.getMenu() instanceof HatchAutomation.Menu ? 52 : lock ? 26 : 0;
        return new ScreenRectangle(left - 28, y + offset, 24, 24);
    }

    static boolean confirming(AbstractContainerScreen<?> screen) { return confirming == screen; }
    static void cancel() { confirming = null; }

    static boolean hover(AbstractContainerScreen<?> screen, double x, double y) {
        var area = bounds(screen);
        boolean over = area != null && x >= area.left() && x < area.right() && y >= area.top() && y < area.bottom();
        if (!over || confirming != screen) cancel();
        return over;
    }

    static void press(AbstractContainerScreen<?> screen) {
        if (!confirming(screen)) {
            confirming = screen;
            return;
        }
        cancel();
        if (SlotFilterClient.supported(screen)) {
            PacketDistributor.sendToServer(new FilterPackets.Clear(screen.getMenu().containerId));
        } else if (screen instanceof MeDeviceScreen me) {
            me.clearFilters();
        } else if (screen instanceof CausalIsolatorScreen isolator) {
            isolator.clearFilters();
        } else {
            int action = menuAction(screen);
            var game = Minecraft.getInstance().gameMode;
            if (action >= 0 && game != null) game.handleInventoryButtonClick(screen.getMenu().containerId, action);
        }
    }
}
