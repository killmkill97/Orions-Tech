package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.menu.SingleMachineMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class SingleMachineScreen extends VoltageMachineScreen<SingleMachineMenu> {
    @Override protected int tier() { return menu.selectedTier(); }
    @Override protected int maximum() { return menu.maximumTier(); }

    public SingleMachineScreen(SingleMachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = menu.layout().height();
        inventoryLabelX = 8;
        inventoryLabelY = menu.layout().inventoryLabelY();
    }

    private net.minecraft.client.gui.components.Button moduleButton;
    @Override protected void init(){
        super.init();
        moduleButton=addRenderableWidget(net.minecraft.client.gui.components.Button.builder(Component.translatable("gui.orionstech.module.patterns"),
                b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,200)).bounds(leftPos+imageWidth-66,topPos+inventoryLabelY-4,58,14).build());
        moduleButton.visible=menu.hasModule();
    }
    @Override protected void containerTick(){super.containerTick();moduleButton.visible=menu.hasModule();}
    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (!overTierSelector(mouseX, mouseY)) {
            int tank = fluidAt(mouseX, mouseY);
            if (tank >= 0) {
                var fluid = menu.fluid(tank);
                var lines = new java.util.ArrayList<Component>();
                lines.add(fluid.isEmpty() ? Component.translatable("screen.orionstech.machine.fluid_empty") : fluid.getHoverName());
                lines.add(Component.literal(fluid.getAmount() + " / 8000 mB"));
                FluidTooltip.append(lines,fluid);
                lines.add(Component.translatable(tank < menu.kind().fluidInputs() ? "screen.orionstech.machine.fluid_input" : "screen.orionstech.machine.fluid_output"));
                graphics.renderComponentTooltip(font, FluidSlotFilterClient.tooltip(this, tank, lines), mouseX, mouseY);
            } else renderTooltip(graphics, mouseX, mouseY);
        }
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        ModGuiStyle.panel(graphics, x, y, imageWidth, imageHeight);
        for (var slot : menu.slots) ModGuiStyle.slot(graphics, x + slot.x, y + slot.y);

        for (int tank = 0; tank < menu.kind().fluidSlots(); tank++) {
            var point = menu.layout().fluid(tank);
            ModGuiStyle.fluidSlot(graphics, x + point.x(), y + point.y());
            FluidTankScreen.drawFluid(graphics, menu.fluid(tank), x + point.x() + 1, y + point.y() + 1, 14, 14, 1);
        }
        MachineProgress.draw(graphics, menu.kind(), x + menu.layout().arrowX(), y + menu.layout().arrowY(),
                menu.progress(), menu.duration());
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 8, 7, 0xFF404040, false);
        if (menu.kind() == dev.oriontech.neoforge.machine.MachineKind.ROCK_GENERATOR) {
            graphics.drawCenteredString(font, Component.translatable("screen.orionstech.rock_generator.adjacent"), 43, 20, 0xFF404040);
            graphics.drawCenteredString(font, Component.translatable("screen.orionstech.rock_generator.source"), 43, 36, 0xFF404040);
        } else graphics.drawCenteredString(font, Component.translatable("screen.orionstech.machine.input"), 43, 20, 0xFF404040);
        graphics.drawCenteredString(font, Component.translatable("screen.orionstech.machine.output"), 133, 20, 0xFF404040);
        graphics.drawString(font, Component.translatable("screen.orionstech.machine.energy",
                menu.energyFe(), menu.energyCapacityFe()), 8, menu.layout().infoY(), 0xFF404040, false);
        graphics.drawString(font, Component.translatable("container.inventory"), inventoryLabelX,
                inventoryLabelY, 0xFF404040, false);
        String status = switch (menu.status()) {
            case 1 -> "screen.orionstech.machine.status.power";
            case 2 -> "screen.orionstech.machine.status.output";
            case 3 -> "screen.orionstech.machine.status.tier";
            case 4 -> "screen.orionstech.machine.status.ebf_required";
            case 5 -> "screen.orionstech.machine.status.mold";
            case 6 -> "screen.orionstech.machine.status.manual";
            case 7 -> "gui.orionstech.slot_filter.invalid_output";
            case 8 -> "gui.orionstech.control.reason.redstone";
            default -> menu.duration() > 0 ? "screen.orionstech.machine.status.running" : "screen.orionstech.machine.status.idle";
        };
        graphics.drawString(font, Component.translatable(status), 8, menu.layout().statusY(), 0xFF404040, false);
    }

    private int fluidAt(double mouseX, double mouseY) {
        for (int tank = 0; tank < menu.kind().fluidSlots(); tank++) {
            var point = menu.layout().fluid(tank);
            if (mouseX >= leftPos + point.x() && mouseX < leftPos + point.x() + 16
                    && mouseY >= topPos + point.y() && mouseY < topPos + point.y() + 16) return tank;
        }
        return -1;
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int tank = fluidAt(mouseX, mouseY);
        if (tank >= 0 && (button == 0 || button == 1)) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 100 + tank);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}



