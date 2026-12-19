package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.boiler.*;
import dev.oriontech.neoforge.registry.ModFluids;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.*;

public final class BoilerScreen extends AbstractContainerScreen<BoilerMenu> {
    public BoilerScreen(BoilerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title); imageWidth = 176; imageHeight = 166; inventoryLabelY = 73;
    }
    private int fluidAt(double x, double y) {
        int px = (int) x - leftPos, py = (int) y - topPos;
        if (py < 43 || py >= 59) return -1;
        return px >= 60 && px < 76 ? 0 : px >= 100 && px < 116 ? 1 : -1;
    }
    @Override public boolean mouseClicked(double x, double y, int button) {
        int fluid = fluidAt(x, y);
        if (fluid >= 0 && (button == 0 || button == 1)) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, fluid); return true;
        }
        return super.mouseClicked(x, y, button);
    }
    @Override protected void renderBg(GuiGraphics graphics, float partial, int mouseX, int mouseY) {
        ModGuiStyle.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        for (var slot : menu.slots) ModGuiStyle.slot(graphics, leftPos + slot.x, topPos + slot.y);
        ModGuiStyle.fluidSlot(graphics, leftPos + 60, topPos + 43);
        ModGuiStyle.fluidSlot(graphics, leftPos + 100, topPos + 43);
        FluidTankScreen.drawFluid(graphics, new FluidStack(Fluids.WATER, menu.water()), leftPos+61, topPos+44, 14, 14, 1);
        FluidTankScreen.drawFluid(graphics, new FluidStack(ModFluids.STEAM.get(), menu.steam()), leftPos+101, topPos+44, 14, 14, 1);
        graphics.drawString(font, "→", leftPos+82, topPos+47, menu.boiling() ? 0xFF404040 : 0xFF888888, false);
        graphics.fill(leftPos+24, topPos+62, leftPos+40, topPos+65, ModGuiStyle.SLOT_BORDER);
        graphics.fill(leftPos+24, topPos+62, leftPos+24+16*menu.fuelFraction()/1000, topPos+65, 0xFFE99A32);
    }
    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 8, 6, 0xFF404040, false);
        graphics.drawString(font, Component.translatable("screen.orionstech.boiler.temperature",
                String.format(Locale.ROOT, "%.1f", menu.heat()/100.0)), 8, 19, 0xFF404040, false);
        graphics.drawString(font, Component.translatable("screen.orionstech.boiler.fuel"), 20, 31, 0xFF404040, false);
        graphics.drawString(font, Component.translatable("screen.orionstech.boiler.water"), 60, 31, 0xFF404040, false);
        graphics.drawString(font, Component.translatable("screen.orionstech.boiler.steam"), 97, 31, 0xFF404040, false);
        graphics.drawString(font, Component.translatable("screen.orionstech.boiler.remainder"), 129, 31, 0xFF404040, false);
        // 상태는 제목 옆의 짧은 문자열로 표시해 인벤토리와 겹치지 않는다.
        String status = menu.paused() ? "manual" : menu.water() == 0 && menu.heat() >= BoilerCycle.BOILING ? "dry_hot"
                : menu.steam() > BoilerCycle.CAPACITY - menu.productionRate() ? "full"
                : menu.boiling() ? "boiling" : menu.burning() ? "heating"
                : menu.heat() > BoilerCycle.AMBIENT ? "cooling" : "idle";
        graphics.drawString(font, Component.translatable("screen.orionstech.boiler." + status), 65, 6,
                status.equals("dry_hot") ? 0xFF9B2222 : 0xFF404040, false);
        graphics.drawString(font, playerInventoryTitle, 8, inventoryLabelY, 0xFF404040, false);
    }
    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        super.render(graphics, mouseX, mouseY, partial);
        int tank = fluidAt(mouseX, mouseY);
        if (tank >= 0) {
            var lines = new ArrayList<Component>();
            lines.add(Component.translatable("screen.orionstech.boiler." + (tank == 0 ? "water" : "steam")));
            lines.add(Component.translatable("screen.orionstech.tank.amount", String.format(Locale.ROOT, "%,d", tank == 0 ? menu.water() : menu.steam()), "8,000"));
            FluidTooltip.append(lines,new FluidStack(tank==0?Fluids.WATER:ModFluids.STEAM.get(),1));
            lines.add(Component.translatable("screen.orionstech.tank.container_hint"));
            if (tank == 0 && menu.water() == 0 && menu.heat() >= BoilerCycle.BOILING)
                lines.add(Component.translatable("screen.orionstech.boiler.danger"));
            graphics.renderComponentTooltip(font, FluidSlotFilterClient.tooltip(this, tank, lines), mouseX, mouseY);
        } else renderTooltip(graphics, mouseX, mouseY);
    }
}

