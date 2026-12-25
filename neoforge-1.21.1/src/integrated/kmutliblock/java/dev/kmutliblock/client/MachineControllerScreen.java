package dev.kmutliblock.client;

import dev.oriontech.neoforge.client.MultiblockTerminal;
import dev.oriontech.neoforge.turbine.LargeCombustionTurbine;
import dev.oriontech.neoforge.pressure.AirCompressor;
import dev.oriontech.neoforge.pressure.Pressure;
import dev.oriontech.neoforge.registry.ModCnc;
import dev.kmutliblock.menu.MachineControllerMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Displays controller formation and recipe progress. */
public final class MachineControllerScreen extends AbstractContainerScreen<MachineControllerMenu> {
    private static final int TEXT_COLOR = MultiblockTerminal.TEXT;
    private Button normal, magnified;

    public MachineControllerScreen(MachineControllerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 300;
        this.imageHeight = menu.isTurbine() ? 196 : menu.isAirCompressor() ? 112 : 154;
    }

    @Override
    protected void init() {
        super.init();
        if (!menu.isCnc()) return;
        for (var view : ModCnc.View.values()) {
            choice(view.ordinal(), 73, view.key(), view.ordinal(), () -> menu.cncView() == view);
        }
        normal = choice(1, 119, "normal", MachineControllerMenu.CNC_NORMAL, () -> !menu.cncMagnified());
        magnified = choice(2, 119, "magnified", MachineControllerMenu.CNC_MAGNIFIED, menu::cncMagnified);
        updateScaleButtons();
    }

    private Button choice(int column, int row, String key, int id, java.util.function.BooleanSupplier selected) {
        return addRenderableWidget(new Button(leftPos + 16 + column * 91, topPos + row, 86, 22,
                Component.translatable("gui.orionstech.cnc." + key),
                button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id),
                message -> message.get()) {
            @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
                boolean activeChoice = selected.getAsBoolean();
                int x = getX(), y = getY();
                int accent = activeChoice ? 0xFF80DEFF : TEXT_COLOR;
                g.fill(x, y, x + width, y + height, isHoveredOrFocused() ? 0xFF344653
                        : activeChoice ? 0xFF183443 : 0xFF202428);
                if (activeChoice) g.fill(x, y + height - 2, x + width, y + height, 0xFF55BCE8);
                g.drawString(font, getMessage(), x + (width - font.width(getMessage())) / 2,
                        y + (height - font.lineHeight) / 2, accent, false);
            }
        });
    }

    private static String percent(double factor) {
        return String.format(java.util.Locale.ROOT, "%.2f", factor * 100);
    }

    private void updateScaleButtons() {
        if (normal != null) normal.visible = magnified.visible = menu.cncView() == ModCnc.View.LOCAL_GROUP;
    }

    @Override protected void containerTick() {
        super.containerTick();
        updateScaleButtons();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        MultiblockTerminal.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        if (menu.isTurbine()) {
            if (menu.isFormed()) MultiblockTerminal.progress(graphics, leftPos + 16, topPos + imageHeight - 28,
                    imageWidth - 32, menu.turbine(1), menu.turbine(2));
            return;
        }
        if (menu.isS7Entities() || menu.isCnc() || menu.isAirCompressor()) return;
        MultiblockTerminal.progress(graphics, leftPos + 16, topPos + imageHeight - 28, imageWidth - 32,
                menu.progress(), menu.duration());
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        MultiblockTerminal.title(graphics, font, title);
        if (menu.isCnc()) {
            graphics.drawString(font, menu.cncStatus(), 16, 36, TEXT_COLOR, false);
            graphics.drawString(font, Component.translatable("gui.orionstech.cnc.view"), 16, 57, TEXT_COLOR, false);
            Component info = Component.translatable("gui.orionstech.cnc." + menu.cncView().key() + ".info");
            graphics.drawWordWrap(font, info, 16, 102, imageWidth - 32, TEXT_COLOR);
            if (menu.cncView() == ModCnc.View.LOCAL_GROUP) {
                graphics.drawString(font, Component.translatable("gui.orionstech.cnc.scale"), 16, 126, TEXT_COLOR, false);
            }
            return;
        }
        MultiblockTerminal.formation(graphics, font, menu.isFormed());
        if (!menu.isFormed()) return;

        if (menu.isTurbine()) {
            String prefix = "gui.orionstech.large_gas_turbine.";
            var fluid = net.minecraft.core.registries.BuiltInRegistries.FLUID.byId(menu.turbine(4));
            Component name = fluid == null || fluid == net.minecraft.world.level.material.Fluids.EMPTY
                    ? Component.literal("—") : fluid.getFluidType().getDescription();
            if (menu.isCombustion()) {
                graphics.drawString(font, Component.translatable(prefix + "status." + menu.turbine(0)), 16, 52, TEXT_COLOR, false);
                graphics.drawString(font, Component.translatable(prefix + "fuel", name,
                        String.format(java.util.Locale.ROOT, "%.2f", menu.turbine(5) / 100.0)), 16, 68, TEXT_COLOR, false);
                String key = "gui.orionstech.large_combustion_generator.";
                int pressure = menu.turbine(6);
                graphics.drawString(font, Component.translatable(key + "power", menu.turbine(3), menu.turbine(9)), 16, 84, TEXT_COLOR, false);
                graphics.drawString(font, Component.translatable(key + "pressure", pressure,
                        percent(LargeCombustionTurbine.fuelEfficiency(pressure))), 16, 100, TEXT_COLOR, false);
                graphics.drawString(font, Component.translatable(key + "oxygen", menu.turbine(7), menu.turbine(8)), 16, 116, TEXT_COLOR, false);
                graphics.drawString(font, Component.translatable(key + "boost",
                        percent(LargeCombustionTurbine.oxygenEfficiency(menu.turbine(7), menu.turbine(8)))), 16, 132, TEXT_COLOR, false);
                graphics.drawString(font, Component.translatable(key + "next",
                        menu.turbine(10) == 0 ? 0 : LargeCombustionTurbine.OXYGEN_PERIOD - menu.turbine(10)), 16, 148, TEXT_COLOR, false);
                return;
            }
            var rotor = dev.oriontech.neoforge.turbine.LargeRotorItem.Material.values()[menu.turbine(6)];
            int time = menu.turbine(7);
            graphics.drawString(font, Component.translatable(prefix + "status." + menu.turbine(0)), 16, 52, TEXT_COLOR, false);
            graphics.drawString(font, Component.translatable(prefix + "rpm", menu.turbine(1), menu.turbine(2)), 16, 68, TEXT_COLOR, false);
            graphics.drawString(font, Component.translatable(prefix + "power", menu.turbine(3), menu.turbine(2)), 16, 84, TEXT_COLOR, false);
            graphics.drawString(font, Component.translatable(prefix + "fuel", name,
                    String.format(java.util.Locale.ROOT, "%.2f", menu.turbine(5) / 100.0)), 16, 100, TEXT_COLOR, false);
            if (rotor != dev.oriontech.neoforge.turbine.LargeRotorItem.Material.EMPTY) {
                graphics.drawString(font, Component.translatable("tooltip.orionstech.large_rotor.material",
                        Component.translatable("tooltip.orionstech.large_rotor.material." + rotor.getSerializedName())), 16, 116, TEXT_COLOR, false);
                graphics.drawString(font, Component.translatable(prefix + "efficiency", rotor.generationPercent, rotor.energyPercent), 16, 132, TEXT_COLOR, false);
                graphics.drawString(font, Component.translatable("tooltip.orionstech.large_rotor.time", time / 3600,
                        time / 60 % 60, time % 60), 16, 148, TEXT_COLOR, false);
            }
            return;
        }
        if (menu.isAirCompressor()) {
            int status = menu.progress();
            boolean running = status == AirCompressor.RUNNING;
            graphics.drawString(font, Component.translatable("gui.orionstech.air_compressor.status." + status),
                    16, 52, TEXT_COLOR, false);
            graphics.drawString(font, Component.translatable("gui.orionstech.air_compressor.production",
                    Pressure.format(running ? AirCompressor.RATE : 0)), 16, 68, TEXT_COLOR, false);
            graphics.drawString(font, Component.translatable("screen.orionstech.recipe_multiblock.power",
                    (running ? AirCompressor.POWER : 0) + " W"), 16, 84, TEXT_COLOR, false);
            return;
        }
        if (menu.isS7Entities()) {
            graphics.drawString(font, Component.translatable("gui.orionstech.s7_entities.source"), 16, 52, TEXT_COLOR, false);
            return;
        }
        String recipe = this.menu.recipeId();
        Component recipeName = recipe.isEmpty()
                ? Component.translatable("screen.kmutliblock.machine_controller.idle")
                : Component.literal(recipe);
        graphics.drawString(this.font,
                Component.translatable("screen.kmutliblock.machine_controller.recipe", recipeName),
                16, 52, TEXT_COLOR, false);

        String remaining = !recipe.isEmpty() && this.menu.duration() > 0
                ? MultiblockTerminal.seconds(menu.remainingTicks()) : "—";
        graphics.drawString(this.font,
                Component.translatable("screen.kmutliblock.machine_controller.remaining", remaining),
                16, 68, TEXT_COLOR, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }
}
