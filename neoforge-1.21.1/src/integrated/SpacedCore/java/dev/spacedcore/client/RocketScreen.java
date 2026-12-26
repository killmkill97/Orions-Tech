package dev.spacedcore.client;

import dev.oriontech.neoforge.client.FluidTankScreen;
import dev.oriontech.neoforge.client.ModGuiStyle;
import dev.oriontech.neoforge.client.MultiblockTerminal;
import dev.oriontech.neoforge.client.SlotFilterClient;
import dev.spacedcore.network.RocketSpeedPayload;
import dev.spacedcore.rocket.RocketSpeed;
import net.minecraft.client.gui.components.EditBox;
import net.neoforged.neoforge.network.PacketDistributor;
import dev.spacedcore.rocket.IonDrive;
import dev.spacedcore.rocket.RocketFlight;
import dev.spacedcore.rocket.RocketMenu;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

public final class RocketScreen extends AbstractContainerScreen<RocketMenu> {
    private static final int LEFT = RocketMenu.CARGO_START_X;
    private static final int RIGHT = RocketMenu.FLUID_START_X;
    private static final int TERMINAL_TOP = 30;
    private EditBox cruise;
    private Button flight;
    private Button returnHome;
    private Button disassemble;
    private Button buildStation;
    private RocketMenu.LaunchType launchType;
    private String launchWarning;
    private static final int BAR_WIDTH = 10;
    private ScrollBar dragging;
    private double grabOffset;
    private final ScrollBar cargoBar = new ScrollBar(false, 174, RocketMenu.CARGO_START_Y);
    private ScrollBar fluidBar;
    private static final int SEARCH_BAR_SPACE = 24;

    public RocketScreen(RocketMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 360;
        imageHeight = menu.imageHeight();
    }
    @Override protected void init() {
        dragging = null;
        menu.fitScreen(height - SEARCH_BAR_SPACE);
        fluidBar = new ScrollBar(true, 342, menu.fluidStartY());
        imageHeight = menu.imageHeight();
        super.init();
        topPos = Math.max(0, Math.min(topPos, height - imageHeight - SEARCH_BAR_SPACE));
        if (menu.hasCreativeEngine()) {
            cruise = addRenderableWidget(new EditBox(font, leftPos + 99, topPos + 6, 78, 17,
                    Component.translatable("gui.orionstech.rocket.cruise")));
            cruise.setMaxLength(RocketSpeed.MAX_LENGTH);
            cruise.setValue(menu.cruiseSpeed());
            cruise.setResponder(this::changeSpeed);
        }
        launchType = menu.launchType();
        launchWarning = launchWarningKey();
        flight = addRenderableWidget(Button.builder(flightLabel(), b -> button(RocketMenu.BUTTON_FLIGHT))
                .bounds(leftPos + LEFT, topPos + imageHeight - 30, RIGHT - LEFT - 8, 20).build());
        returnHome = addRenderableWidget(Button.builder(Component.translatable("gui.orionstech.rocket.return_home"),
                b -> button(RocketMenu.BUTTON_RETURN_HOME)).bounds(leftPos + LEFT, topPos + imageHeight - 30,
                RIGHT - LEFT - 8, 20).build());
        disassemble = addRenderableWidget(Button.builder(Component.translatable("gui.spaced_core.rocket.disassemble"), b -> button(RocketMenu.BUTTON_DISASSEMBLE))
                .bounds(leftPos + RIGHT, topPos + imageHeight - 30, imageWidth - RIGHT - 8, 20).build());
        buildStation = addRenderableWidget(Button.builder(Component.translatable("gui.orionstech.rocket.build_station"),
                b -> button(RocketMenu.BUTTON_BUILD)).bounds(leftPos + 123, topPos + imageHeight - 30, 119, 20).build());
        updateButtons();
    }
    private void changeSpeed(String text) {
        boolean valid = RocketSpeed.parse(text) > 0;
        cruise.setTextColor(valid ? 0xFFE0E0E0 : 0xFFFF7878);
        if (valid && minecraft.player != null && !minecraft.player.isSpectator()) {
            menu.setCruiseSpeed(text);
            PacketDistributor.sendToServer(new RocketSpeedPayload(menu.containerId, text));
        }
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (cruise != null && cruise.isFocused() && key != 256) {
            if (key == 257 || key == 335) setFocused(null);
            else cruise.keyPressed(key, scan, modifiers);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    private void button(int id) {
        if (minecraft != null && minecraft.gameMode != null && minecraft.player != null && !minecraft.player.isSpectator()) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    private Component flightLabel() {
        if (launchWarning != null) return Component.translatable(launchWarning);
        return Component.translatable(switch (launchType) {
            case PLANET -> "gui.orionstech.rocket.explore_planet";
            case SATELLITE, ORBIT -> "gui.orionstech.rocket.deploy_satellite";
            case DOCK -> "gui.orionstech.rocket.dock";
            case MINING -> "gui.orionstech.mining.launch";
            case TEST -> "gui.spaced_core.rocket.test_flight";
        });
    }

    private String launchWarningKey() {
        int phase = menu.value(4);
        if (phase != RocketFlight.Phase.READY.ordinal() && phase != RocketFlight.Phase.LANDED.ordinal()) return null;
        if (menu.ionPowered()) {
            if (menu.cellEnergy() < (long) menu.value(1) * IonDrive.FE_PER_TICK) return "message.orionstech.rocket.no_drive_power";
            return !menu.hasInfiniteFuel() && !menu.hasXenon() ? "message.orionstech.rocket.no_xenon" : null;
        }
        if (menu.hasInfiniteFuel()) return null;
        if (menu.value(2) <= 0) return "message.orionstech.rocket.no_fuel";
        return menu.oxidizerUnits() <= 0 ? "message.orionstech.rocket.no_oxidizer" : null;
    }

    @Override protected void containerTick() {
        super.containerTick();
        updateButtons();
        var type = menu.launchType();
        String warning = launchWarningKey();
        if (launchType != type || !java.util.Objects.equals(launchWarning, warning)) {
            launchType = type;
            launchWarning = warning;
            flight.setMessage(flightLabel());
        }
    }

    private void updateButtons() {
        boolean editable = minecraft.player != null && !minecraft.player.isSpectator();
        if (cruise != null) {
            cruise.setEditable(editable);
            if (!cruise.isFocused() && !cruise.getValue().equals(menu.cruiseSpeed())) {
                cruise.setResponder(null);
                cruise.setValue(menu.cruiseSpeed());
                cruise.setTextColor(0xFFE0E0E0);
                cruise.setResponder(this::changeSpeed);
            }
        }
        returnHome.visible = returnHome.active = editable && menu.canReturnHome(minecraft.player);
        flight.visible = !returnHome.visible;
        boolean orbit = flight.visible && menu.launchType() == RocketMenu.LaunchType.ORBIT;
        buildStation.visible = orbit;
        buildStation.active = orbit && editable && menu.value(7) == 1;
        flight.setWidth(orbit ? 109 : RIGHT - LEFT - 8);
        disassemble.setX(leftPos + (orbit ? 246 : RIGHT));
        disassemble.setWidth(imageWidth - (orbit ? 246 : RIGHT) - 8);
        flight.active = editable && menu.value(7) == 1;
        disassemble.active = editable && menu.canDisassemble();
    }

    private int terminalBottom() {
        return menu.fluidTankGroupCount() > 0 ? menu.fluidStartY() - 19 : imageHeight - 40;
    }

    @Override protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        ModGuiStyle.panel(g, leftPos, topPos, imageWidth, imageHeight);
        g.fill(leftPos + RIGHT, topPos + TERMINAL_TOP, leftPos + imageWidth - 8, topPos + terminalBottom(), ModGuiStyle.BORDER);
        ModGuiStyle.slot(g, leftPos + menu.linkerSlotX(), topPos + menu.linkerSlotY());
        int first = menu.firstCargoRow() * RocketMenu.CARGO_COLUMNS;
        int end = Math.min(menu.cargoSlotCount(), first + menu.visibleCargoRows() * RocketMenu.CARGO_COLUMNS);
        drawSlots(g, menu.cargoSlotOffset() + first, menu.cargoSlotOffset() + end);
        drawSlots(g, menu.cargoSlotOffset() + menu.cargoSlotCount(), menu.slots.size());
        cargoBar.draw(g, mouseX, mouseY);
        fluidBar.draw(g, mouseX, mouseY);
        for (int group = menu.firstFluidGroup(); group < menu.firstFluidGroup() + menu.visibleFluidRows(); group++) {
            FluidStack fluid = menu.fluidStack(group);
            int capacity = menu.fluidCapacity(group);
            drawFluidSlot(g, leftPos + menu.fluidSlotX(group), topPos + menu.fluidSlotY(group), fluid,
                    capacity <= 0 ? 0F : fluid.getAmount() / (float) capacity, false, mouseX, mouseY);
            drawFluidSlot(g, leftPos + menu.fluidFilterX(group), topPos + menu.fluidFilterY(group),
                    menu.fluidFilter(group), 1F, true, mouseX, mouseY);
        }
    }

    private void drawSlots(GuiGraphics g, int start, int end) {
        for (int i = start; i < end; i++) {
            var slot = menu.getSlot(i);
            ModGuiStyle.slot(g, leftPos + slot.x, topPos + slot.y);
        }
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        MultiblockTerminal.title(g, font, title);
        int heading = MultiblockTerminal.TITLE;
        if (cruise != null) {
            fitted(g, Component.translatable("gui.orionstech.rocket.cruise").append(" m/s, c"), 48, 11, 47, heading);
        }
        g.drawString(font, Component.translatable("gui.spaced_core.rocket.linker"), menu.linkerSlotX() + 22, menu.linkerSlotY() + 4, heading, false);
        g.drawString(font, Component.translatable("gui.spaced_core.rocket.cargo"), LEFT, 31, heading, false);
        if (menu.cargoSlotCount() == 0) {
            g.drawString(font, Component.translatable("gui.spaced_core.rocket.no_cargo"), LEFT, 48, heading, false);
        } else if (cargoBar.scrollable()) {
            String range = (menu.firstCargoRow() + 1) + "–" + (menu.firstCargoRow() + menu.visibleCargoRows()) + " / " + menu.cargoRows();
            g.drawString(font, range, cargoBar.x - 3 - font.width(range), 31, heading, false);
        }
        g.drawString(font, playerInventoryTitle, LEFT, menu.playerInventoryStartY() - 13, heading, false);
        drawTelemetry(g);
        if (menu.fluidTankGroupCount() == 0) return;
        g.drawString(font, Component.translatable("gui.spaced_core.rocket.fluid_tanks"), RIGHT, menu.fluidStartY() - 13, heading, false);
        for (int group = menu.firstFluidGroup(); group < menu.firstFluidGroup() + menu.visibleFluidRows(); group++) {
            var text = Component.translatable("gui.spaced_core.rocket.fluid_tank_group", group + 1,
                    menu.fluidStack(group).getAmount(), menu.fluidCapacity(group));
            int x = menu.fluidFilterX(group) + 21;
            int end = fluidBar.scrollable() ? fluidBar.x - 3 : imageWidth - 8;
            fitted(g, text, x, menu.fluidSlotY(group) + 4, end - x, heading);
        }
    }

    private void drawTelemetry(GuiGraphics g) {
        int weightLimit = menu.liftLimit();
        List<FormattedCharSequence> warning = !menu.hasCreativeEngine() && menu.value(0) > weightLimit
                ? font.split(Component.translatable("gui.spaced_core.rocket.overweight"), textWidth()) : List.of();
        int stats = menu.hasInfiniteFuel() && !menu.ionPowered() ? 8 : 9;
        int lines = stats + warning.size();
        int height = terminalBottom() - TERMINAL_TOP;
        int gap = Math.min(18, (height - 4) / lines);
        int y = TERMINAL_TOP + (height - (lines - 1) * gap - font.lineHeight) / 2;
        line(g, y, "weight", menu.value(0), menu.hasCreativeEngine() ? "∞" : weightLimit);
        if (menu.hasInfiniteFuel()) {
            fitted(g, Component.translatable("gui.orionstech.rocket.infinite_fuel"), RIGHT + 6, y + gap, textWidth(), MultiblockTerminal.TEXT);
        } else if (menu.ionPowered()) {
            line(g, y + gap, "xenon", String.format(Locale.ROOT, "%.3f", (menu.xenonUnits() - menu.burnFraction()) / IonDrive.TICKS_PER_MB), menu.value(3));
        } else line(g, y + gap, "fuel", String.format(Locale.ROOT, "%.1f", Math.max(0, menu.value(2) - menu.burnFraction()) / 2.0), menu.value(3));
        if (menu.ionPowered()) {
            line(g, y + 2 * gap, "cell_energy", menu.cellEnergy());
            y += gap;
        } else if (!menu.hasInfiniteFuel()) {
            line(g, y + 2 * gap, "oxidizer", String.format(Locale.ROOT, "%.2f", Math.max(0, menu.oxidizerUnits() - menu.burnFraction()) / 4.0), menu.oxidizerCapacity());
            y += gap;
        }
        boolean asteroid = launchType == RocketMenu.LaunchType.MINING;
        if (menu.ionPowered()) {
            line(g, y + 2 * gap, "ion_cost", menu.hasInfiniteFuel() ? 0 : String.format(Locale.ROOT, "%.4g", menu.xenonRate()), menu.value(1) * IonDrive.FE_PER_TICK);
        } else line(g, y + 2 * gap, "consumption", asteroid || menu.hasInfiniteFuel() ? 0 : menu.value(0) * 10);
        line(g, y + 3 * gap, "altitude", String.format(Locale.ROOT, "%.2f", menu.value(5) / 100.0));
        if (asteroid) {
            fitted(g, Component.translatable("gui.orionstech.mining.drills", menu.miningDrills()), RIGHT + 6, y + 4 * gap,
                    textWidth(), menu.miningDrills() == 0 ? 0xFFFF7878 : 0xFF8DE0AE);
        } else {
            line(g, y + 4 * gap, "max_flight", menu.hasInfiniteFuel() && !menu.ionPowered() ? "∞" : String.format(Locale.ROOT, "%.1f", menu.value(11) / 100.0));
        }
        line(g, y + 5 * gap, "speed", String.format(Locale.ROOT, "%.2f", menu.value(6) / 100.0));
        var phases = RocketFlight.Phase.values();
        String phase = phases[Math.clamp(menu.value(4), 0, phases.length - 1)].name().toLowerCase(Locale.ROOT);
        line(g, y + 6 * gap, "phase", Component.translatable("gui.spaced_core.rocket.phase." + phase));
        line(g, y + 7 * gap, "oxygen", menu.value(8), menu.value(9));
        for (int i = 0; i < warning.size(); i++) {
            g.drawString(font, warning.get(i), RIGHT + 6, y + (8 + i) * gap, 0xFFFFB481, false);
        }
    }

    private int textWidth() { return imageWidth - RIGHT - 8 - 12; }

    private void line(GuiGraphics g, int y, String key, Object... values) {
        fitted(g, Component.translatable("gui.spaced_core.rocket." + key, values), RIGHT + 6, y, textWidth(), MultiblockTerminal.TEXT);
    }

    private void fitted(GuiGraphics g, Component text, int x, int y, int width, int color) {
        int length = font.width(text);
        if (length <= width) {
            g.drawString(font, text, x, y, color, false);
            return;
        }
        float scale = (float) width / length;
        g.pose().pushPose();
        g.pose().translate(x, y + (1F - scale) * font.lineHeight / 2F, 0);
        g.pose().scale(scale, scale, 1F);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g,mouseX,mouseY,partialTick);
        for (int group = menu.firstFluidGroup(); group < menu.firstFluidGroup() + menu.visibleFluidRows(); group++) {
            if (overFluidTank(group,mouseX,mouseY)) {
                FluidStack stack = menu.fluidStack(group);
                g.renderComponentTooltip(font,stack.isEmpty() ? List.of(Component.translatable("screen.spaced_core.fluid_tank.capacity",menu.fluidCapacity(group)))
                        : List.of(stack.getHoverName(),Component.translatable("screen.spaced_core.fluid_tank.tooltip_amount",stack.getAmount(),menu.fluidCapacity(group)).withStyle(ChatFormatting.GRAY),Component.translatable("screen.spaced_core.fluid_hatch.bucket_hint").withStyle(ChatFormatting.DARK_GRAY)),mouseX,mouseY);
                return;
            }
            if (overFluidFilter(group,mouseX,mouseY)) {
                FluidStack filter = menu.fluidFilter(group);
                g.renderComponentTooltip(font,filter.isEmpty() ? List.of(Component.translatable("screen.spaced_core.fluid_tank.filter.empty"))
                        : List.of(Component.translatable("screen.spaced_core.fluid_tank.filter.value",filter.getHoverName()),Component.translatable("screen.spaced_core.fluid_tank.filter.clear").withStyle(ChatFormatting.DARK_GRAY)),mouseX,mouseY);
                return;
            }
        }
        renderTooltip(g,mouseX,mouseY);
    }
    private final class ScrollBar {
        private final boolean fluid;
        private final int x, y;

        ScrollBar(boolean fluid, int x, int y) {
            this.fluid = fluid;
            this.x = x;
            this.y = y;
        }

        int visible() { return fluid ? menu.visibleFluidRows() : menu.visibleCargoRows(); }
        int total() { return fluid ? menu.fluidTankGroupCount() : menu.cargoRows(); }
        int first() { return fluid ? menu.firstFluidGroup() : menu.firstCargoRow(); }
        boolean scrollable() { return total() > visible(); }
        int height() { return visible() * (fluid ? RocketMenu.FLUID_ROW_HEIGHT : RocketMenu.SLOT_SIZE); }
        int thumbHeight() { return Math.max(10, height() * visible() / total()); }
        int travel() { return height() - thumbHeight(); }
        int thumbY() { return topPos + y + Math.round((float) first() * travel() / (total() - visible())); }

        boolean contains(double mx, double my, boolean includeSlots) {
            int start = includeSlots ? (fluid ? RocketMenu.FLUID_START_X : RocketMenu.CARGO_START_X) : x;
            return scrollable() && mx >= leftPos + start && mx < leftPos + x + BAR_WIDTH
                    && my >= topPos + y && my < topPos + y + height();
        }

        void draw(GuiGraphics g, int mouseX, int mouseY) {
            if (!scrollable()) return;
            int left = leftPos + x, top = thumbY(), bottom = top + thumbHeight();
            boolean active = dragging == this || contains(mouseX, mouseY, false);
            g.fill(left, topPos + y, left + BAR_WIDTH, topPos + y + height(), ModGuiStyle.SLOT_BORDER);
            g.fill(left + 1, top, left + BAR_WIDTH - 1, bottom, active ? 0xFF55BCE8 : ModGuiStyle.SLOT_BACKGROUND);
            g.fill(left + 1, top, left + BAR_WIDTH - 1, top + 1, 0xFFEEEEEE);
            int mid = (top + bottom) / 2;
            for (int dy = -2; dy <= 2; dy += 2) g.fill(left + 3, mid + dy, left + 7, mid + dy + 1, ModGuiStyle.SLOT_BORDER);
        }

        void scrollTo(int row) {
            if (fluid) menu.scrollFluids(row);
            else {
                hoveredSlot = null;
                menu.scrollCargo(row);
            }
        }

        void grab(double mouseY) {
            dragging = this;
            double offset = mouseY - thumbY();
            if (offset >= 0 && offset < thumbHeight()) {
                grabOffset = mouseY - topPos - y - (double) first() * travel() / (total() - visible());
                return;
            }
            grabOffset = thumbHeight() / 2.0;
            drag(mouseY);
        }

        void drag(double mouseY) {
            double fraction = Math.clamp((mouseY - topPos - y - grabOffset) / travel(), 0.0, 1.0);
            scrollTo((int) Math.round(fraction * (total() - visible())));
        }
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (dragging == null && !isQuickCrafting && vertical != 0) {
            var bar = cargoBar.contains(x, y, true) ? cargoBar : fluidBar.contains(x, y, true) ? fluidBar : null;
            if (bar != null) {
                bar.scrollTo(bar.first() - (int) Math.signum(vertical) * (hasShiftDown() ? bar.visible() : 1));
                return true;
            }
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (dragging == null || button != 0) return super.mouseDragged(x, y, button, dx, dy);
        dragging.drag(y);
        return true;
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (dragging == null || button != 0) return super.mouseReleased(x, y, button);
        dragging = null;
        return true;
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && !isQuickCrafting) {
            if (cargoBar.contains(x, y, false)) { cargoBar.grab(y); return true; }
            if (fluidBar.contains(x, y, false)) { fluidBar.grab(y); return true; }
        }
        if (minecraft != null && minecraft.gameMode != null) for (int group = menu.firstFluidGroup(); group < menu.firstFluidGroup() + menu.visibleFluidRows(); group++) {
            if (button == 1 && overFluidFilter(group,x,y)) { this.button(menu.clearFluidFilterButton(group)); return true; }
            if ((button == 0 || button == 1) && overFluidTank(group,x,y)) { this.button(menu.fluidClickButton(group)); return true; }
        }
        return super.mouseClicked(x,y,button);
    }
    public int fluidTankGroupCount() { return menu.fluidTankGroupCount(); }
    public int fluidFilterSlotLeft(int group) { return leftPos + menu.fluidFilterX(group); }
    public int fluidFilterSlotTop(int group) { return topPos + menu.fluidFilterY(group); }
    public void setFluidFilterFromRecipeViewer(int group, Fluid fluid) { if (fluid != null && fluid != Fluids.EMPTY) button(RocketMenu.fluidFilterButtonId(group,fluid)); }

    private void drawFluidSlot(GuiGraphics g, int x, int y, FluidStack stack, float ratio, boolean filter, int mouseX, int mouseY) {
        ModGuiStyle.fluidSlot(g, x, y);
        if (!stack.isEmpty()) {
            FluidTankScreen.drawFluid(g, stack, x, y, 16, 16, ratio, filter ? 0.48F : 1F);
            if (filter) SlotFilterClient.outline(g, x, y, 2, false);
        }
        if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) g.fill(x, y, x + 16, y + 16, 0x66FFFFFF);
    }

    private boolean overFluidTank(int group,double x,double y) { return over(x,y,menu.fluidSlotX(group),menu.fluidSlotY(group)); }
    private boolean overFluidFilter(int group,double x,double y) { return over(x,y,menu.fluidFilterX(group),menu.fluidFilterY(group)); }
    private boolean over(double x,double y,int slotX,int slotY) { return x >= leftPos+slotX && x < leftPos+slotX+16 && y >= topPos+slotY && y < topPos+slotY+16; }
}
