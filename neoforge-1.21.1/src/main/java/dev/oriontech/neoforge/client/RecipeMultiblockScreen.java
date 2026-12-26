package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.heat.MachineHeat;
import dev.oriontech.neoforge.registry.ModLargeElectrolyzer;
import dev.oriontech.neoforge.machine.ParallelCosts;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.multiblock.RecipeMultiblockMenu;
import dev.oriontech.neoforge.multiblock.MetalForming;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Shared black terminal and overclock tab for recipe multiblocks. */
public final class RecipeMultiblockScreen extends VoltageMachineScreen<RecipeMultiblockMenu> {
    private static final int SELECT_X = 176, SELECT_Y = 31, ROW = 17, WIDTH = 108;
    private boolean expanded;
    private static final int TEXT = MultiblockTerminal.TEXT;

    public RecipeMultiblockScreen(RecipeMultiblockMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 300;
        imageHeight = menu.metalForming() ? 208 : menu.parallelMachine() ? 192 : 160;
    }

    @Override protected int tier() { return Math.clamp(menu.value(3), 0, PowerTier.values().length - 1); }
    @Override protected int maximum() { return Math.clamp(menu.value(4), 0, PowerTier.values().length - 1); }
    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        MultiblockTerminal.panel(graphics, leftPos, topPos, imageWidth, imageHeight);

        if (menu.parallelMachine() && menu.value(0) == 0) return;
        MultiblockTerminal.progress(graphics, leftPos + 16, topPos + imageHeight - 28, imageWidth - 32, menu.value(1), menu.value(2));
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        MultiblockTerminal.title(graphics, font, title);
        MultiblockTerminal.formation(graphics, font, menu.value(0) > 0);
        if (menu.parallelMachine() && menu.value(0) == 0) {
            expanded = false;
            return;
        }
        int y = 52;
        int status = menu.value(5);
        var label = status == 9 && menu.metalForming() ? Component.translatable("screen.orionstech.forming.trip")
                : Component.translatable("screen.orionstech.ebf.status." + Math.clamp(status, 0, 9));
        graphics.drawString(font, label, 16, y, status == 9 ? 0xFFFF6868 : TEXT, false);
        y += 16;
        if (menu.vacuumCooler() || menu.parallelMachine()) {
            Component operation = Component.translatable("screen.orionstech.recipe_multiblock.vacuum", coolerOutput());
            graphics.drawString(font, font.split(operation, imageWidth - 32).getFirst(), 16, y, TEXT, false);
        } else {
            graphics.drawString(font, menu.chemicalReactor()
                    ? Component.translatable("screen.orionstech.lcr.coil_grade", menu.value(9))
                    : Component.translatable("screen.orionstech.recipe_multiblock.laser"), 16, y, TEXT, false);
        }
        y += 16;

        int baseDuration = Math.max(0, menu.value(2));
        int speed = Math.max(1, menu.value(6));
        if (baseDuration > 0) {
            int duration = (baseDuration + speed - 1) / speed;
            int progress = menu.value(1) >= baseDuration ? duration : Math.max(0, menu.value(1)) / speed;
            long remainingTicks = Math.max(0L, (long) baseDuration - menu.value(1));
            remainingTicks = (remainingTicks + speed - 1) / speed;
            String elapsed = MultiblockTerminal.seconds(progress);
            String total = MultiblockTerminal.seconds(duration);
            String remaining = MultiblockTerminal.seconds(remainingTicks);
            graphics.drawString(font, Component.translatable("screen.orionstech.ebf.progress", elapsed, total), 16, y, TEXT, false);
            y += 16;
            graphics.drawString(font, Component.translatable("screen.orionstech.recipe_multiblock.remaining", remaining),
                    16, y, TEXT, false);
        } else {
            graphics.drawString(font, Component.translatable("screen.orionstech.recipe_multiblock.remaining", "--"),
                    16, y, TEXT, false);
        }

        long power = (menu.value(7) & 0xFFFFL) | ((menu.value(8) & 0xFFFFL) << 16);
        String profile = PowerTier.values()[tier()].label() + "  /  " + power + " FE/t";
        graphics.drawString(font, Component.translatable("screen.orionstech.recipe_multiblock.power", profile),
                16, 116, TEXT, false);
        if (menu.parallelMachine()) renderParallel(graphics, mouseX - leftPos, mouseY - topPos);
    }

    private void renderParallel(GuiGraphics g, int x, int y) {
        int pressure = (menu.value(18) & 65535) | (menu.value(19) << 16);
        int temp = menu.value(17);
        int lanes = menu.value(21);
        var costs = ParallelCosts.fromFlags(menu.value(22));
        int rate = (menu.value(23) & 65535) | (menu.value(24) << 16);
        g.drawString(font, Component.translatable("screen.orionstech.forming.parallel", menu.value(15), menu.value(16)),
                SELECT_X, 116, TEXT, false);
        if (menu.metalForming()) g.drawString(font, Component.translatable("screen.orionstech.forming.pressure", pressure, rate).append(costs.pressureMark()),
                16, 132, pressure < 2000 ? 0xFFFF6868 : TEXT, false);
        boolean hot = menu.metalForming() ? temp >= MetalForming.NORMAL * 10 : temp > MachineHeat.NORMAL * 10;
        int heat = menu.metalForming() ? costs.heatMultiplier(lanes) * MetalForming.BASE_HEAT
                : lanes > 0 ? ModLargeElectrolyzer.HEAT_PER_TICK : 0;
        int heatY = menu.metalForming() ? 148 : 132;
        g.drawString(font, Component.translatable("screen.orionstech.forming.heat",
                (temp / 10) + "." + temp % 10, heat).append(costs.heatMark()), 16, heatY, hot ? 0xFFFF6868 : TEXT, false);
        if (hot) g.drawString(font, Component.translatable("screen.orionstech.forming.overheat", menu.value(20)),
                16, heatY + 16, 0xFFFF6868, false);
        if (!menu.metalForming()) return;
        int selected = Math.clamp(menu.value(14), 0, MetalForming.MODES.size()-1);
        int hover = row(x, y);
        for (int i = 0; i <= (expanded ? MetalForming.MODES.size() : 0); i++) {
            int top = SELECT_Y + ROW * i;
            int mode = i == 0 ? selected : i - 1;
            g.fill(SELECT_X, top, SELECT_X + WIDTH, top + ROW, 0xFF516876);
            g.fill(SELECT_X + 1, top + 1, SELECT_X + WIDTH - 1, top + ROW - 1,
                    hover == i ? 0xFF25465C : 0xFF111820);
            var text = Component.translatable("container.orionstech." + MetalForming.MODES.get(mode).id());
            g.drawString(font, text, SELECT_X + 5, top + 4, mode == selected ? 0xFF55BCE8 : TEXT, false);
        }
        g.drawString(font, expanded ? "▲" : "▼", SELECT_X + WIDTH - 14, SELECT_Y + 4, TEXT, false);
        if (expanded && menu.value(2) > 0)
            g.renderTooltip(font, Component.translatable("screen.orionstech.forming.next"), x, y);
    }

    private int row(double x, double y) {
        if (x < SELECT_X || x >= SELECT_X + WIDTH || y < SELECT_Y) return -1;
        int i = (int)((y - SELECT_Y) / ROW);
        return i <= (expanded ? MetalForming.MODES.size() : 0) ? i : -1;
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (menu.metalForming() && menu.value(0) > 0) {
            int choice = row(x - leftPos, y - topPos);
            if (choice >= 0 && button == 0) {
                expanded = choice == 0 && !expanded;
                if (choice > 0) minecraft.gameMode.handleInventoryButtonClick(menu.containerId,
                        RecipeMultiblockMenu.MODE_BUTTON + choice - 1);
                return true;
            }
            expanded = false;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (expanded && key == 256) {
            expanded = false;
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    private Component coolerOutput() {
        int item = menu.coolerOutputItem();
        int fluid = menu.coolerOutputFluid();
        if (menu.value(2) <= 0 || (item == 0 && fluid == 0))
            return Component.translatable("screen.orionstech.ebf.none");
        var output = Component.empty();
        if (item != 0) output.append(BuiltInRegistries.ITEM.byId(item).getDescription());
        if (fluid != 0) {
            if (item != 0) output.append(" + ");
            output.append(Component.translatable(BuiltInRegistries.FLUID.byId(fluid).getFluidType().getDescriptionId()));
        }
        return output;
    }
}
