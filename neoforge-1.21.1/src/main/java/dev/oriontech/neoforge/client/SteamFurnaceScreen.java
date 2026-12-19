package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.menu.SteamFurnaceMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class SteamFurnaceScreen extends AbstractContainerScreen<SteamFurnaceMenu> {
    public SteamFurnaceScreen(SteamFurnaceMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 236;
        imageHeight = 225;
        inventoryLabelX = 38;
        inventoryLabelY = 130;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int left = leftPos;
        int top = topPos;
        MultiblockTerminal.panel(graphics, left, top, imageWidth, imageHeight, 126);
        for (var slot : menu.slots) {
            ModGuiStyle.slot(graphics, left + slot.x, top + slot.y);
        }
        MultiblockTerminal.progress(graphics, left + 16, top + 107, imageWidth - 32, menu.progress(), menu.duration());
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        MultiblockTerminal.title(graphics, font, title);
        graphics.drawString(font, Component.translatable("screen.orionstech.steam_furnace.inputs"), 25, 35, MultiblockTerminal.TEXT, false);
        graphics.drawString(font, Component.translatable("screen.orionstech.steam_furnace.outputs"), 175, 35, MultiblockTerminal.TEXT, false);
        Component structureStatus = Component.translatable(menu.isFormed()
                ? "screen.orionstech.steam_furnace.formed"
                : "screen.orionstech.steam_furnace.unformed");
        graphics.drawString(font, structureStatus, 16, 72, MultiblockTerminal.TEXT, false);
        String machineStatusKey = switch (menu.machineStatus()) {
            case RUNNING -> "screen.orionstech.steam_furnace.status.running";
            case IDLE -> "screen.orionstech.steam_furnace.status.idle";
            case STOPPED -> "screen.orionstech.steam_furnace.status.stopped";
        };
        graphics.drawString(font, Component.translatable(machineStatusKey),
                16 + font.width(structureStatus) + 8, 72, MultiblockTerminal.TEXT, false);

        String remaining = menu.duration() > 0 ? MultiblockTerminal.seconds(Math.max(0, menu.duration() - menu.progress())) : "--";
        if (menu.machineStatus() == dev.oriontech.neoforge.multiblock.SteamFurnaceRuntime.MachineStatus.STOPPED) {
            String reasonKey = switch (menu.stopReason()) {
                case STRUCTURE_INCOMPLETE -> "screen.orionstech.steam_furnace.reason.structure";
                case STEAM -> "screen.orionstech.steam_furnace.reason.steam";
                case OUTPUT_FULL -> "screen.orionstech.steam_furnace.reason.output";
                case STEAM_AND_OUTPUT -> "screen.orionstech.steam_furnace.reason.steam_and_output";
                case MANUAL -> "screen.orionstech.machine.status.manual";
                case NONE -> "";
            };
            if (!reasonKey.isEmpty()) {
                graphics.drawString(font, Component.translatable(reasonKey), 16, 85, MultiblockTerminal.TEXT, false);
            }
        }
        graphics.drawString(font, Component.translatable("screen.orionstech.recipe_multiblock.remaining", remaining), 16, 96, MultiblockTerminal.TEXT, false);
        graphics.drawString(font, Component.translatable("container.inventory"), inventoryLabelX,
                inventoryLabelY, MultiblockTerminal.TITLE, false);
    }
}

