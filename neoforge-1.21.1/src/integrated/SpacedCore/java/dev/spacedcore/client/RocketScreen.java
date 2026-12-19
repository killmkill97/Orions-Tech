package dev.spacedcore.client;

import dev.oriontech.neoforge.client.ModGuiStyle;
import dev.spacedcore.item.RocketLinkerItem;
import dev.spacedcore.rocket.RocketFlight;
import dev.spacedcore.rocket.RocketMenu;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

public final class RocketScreen extends AbstractContainerScreen<RocketMenu> {
    private static final ResourceLocation WATER_STILL = ResourceLocation.withDefaultNamespace("block/water_still");
    private Button flight;
    private Button disassemble;
    private boolean asteroid;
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
        asteroid = RocketLinkerItem.asteroid(menu.linker()).isPresent();
        flight = addRenderableWidget(Button.builder(flightLabel(), b -> button(RocketMenu.BUTTON_FLIGHT))
                .bounds(leftPos + 12, topPos + imageHeight - 32, (imageWidth - 36) / 2, 20).build());
        disassemble = addRenderableWidget(Button.builder(Component.translatable("gui.spaced_core.rocket.disassemble"), b -> button(RocketMenu.BUTTON_DISASSEMBLE))
                .bounds(leftPos + 24 + (imageWidth - 36) / 2, topPos + imageHeight - 32, (imageWidth - 36) / 2, 20).build());
    }
    private void button(int id) { if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id); }
    private Component flightLabel() {
        return Component.translatable(asteroid ? "gui.orionstech.mining.launch" : "gui.spaced_core.rocket.test_flight");
    }

    @Override protected void containerTick() {
        super.containerTick();
        flight.active = menu.value(7) == 1;
        disassemble.active = menu.canDisassemble();
        boolean linked = RocketLinkerItem.asteroid(menu.linker()).isPresent();
        if (asteroid != linked) {
            asteroid = linked;
            flight.setMessage(flightLabel());
        }
    }

    @Override protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF25282D);
        g.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, 0xFF15171B);
        g.fill(leftPos + 8, topPos + 29, leftPos + imageWidth - 8, topPos + 30, 0xFF545A64);
        drawSlot(g, leftPos + menu.linkerSlotX(), topPos + menu.linkerSlotY());
        int start = menu.firstCargoRow() * RocketMenu.CARGO_COLUMNS;
        int end = Math.min(menu.cargoSlotCount(), start + menu.visibleCargoRows() * RocketMenu.CARGO_COLUMNS);
        for (int i = start; i < end; i++) {
            var slot = menu.getSlot(menu.cargoSlotOffset() + i);
            drawSlot(g, leftPos + slot.x, topPos + slot.y);
        }
        cargoBar.draw(g, mouseX, mouseY);
        fluidBar.draw(g, mouseX, mouseY);
        for (int group = menu.firstFluidGroup(); group < menu.firstFluidGroup() + menu.visibleFluidRows(); group++) {
            FluidStack fluid = menu.fluidStack(group);
            drawFluidSlot(g, leftPos + menu.fluidSlotX(group), topPos + menu.fluidSlotY(group), fluid,
                    menu.fluidCapacity(group) <= 0 ? 0F : fluid.getAmount() / (float) menu.fluidCapacity(group), mouseX, mouseY);
            drawFluidSlot(g, leftPos + menu.fluidFilterX(group), topPos + menu.fluidFilterY(group), menu.fluidFilter(group), 1F, mouseX, mouseY);
        }
        for (int row = 0; row < 3; row++) for (int column = 0; column < 9; column++) drawSlot(g, leftPos + 8 + column * 18, topPos + menu.playerInventoryStartY() + row * 18);
        for (int column = 0; column < 9; column++) drawSlot(g, leftPos + 8 + column * 18, topPos + menu.playerInventoryStartY() + 58);
    }
    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 12, 12, 0xFFFFFF, false);
        g.drawString(font, Component.translatable("gui.spaced_core.rocket.linker"), 182, 14, 0xD5D8DF, false);
        g.drawString(font, Component.translatable("gui.spaced_core.rocket.cargo"), 12, 32, 0xD5D8DF, false);
        if (menu.cargoSlotCount() == 0) g.drawString(font, Component.translatable("gui.spaced_core.rocket.no_cargo"), 12, 50, 0x8D949E, false);
        if (cargoBar.scrollable()) {
            String range = (menu.firstCargoRow() + 1) + "–" + (menu.firstCargoRow() + menu.visibleCargoRows()) + " / " + menu.cargoRows();
            g.drawString(font, range, 169 - font.width(range), 32, 0x95AEC5, false);
        }
        boolean tanks = menu.fluidTankGroupCount() > 0;
        boolean compact = menu.compact();
        int y = compact ? 34 : tanks ? 37 : 42;
        int gap = compact ? 11 : tanks ? 13 : 18;
        line(g,y,"weight",menu.value(0),menu.value(1) * RocketFlight.BLOCKS_PER_ENGINE);
        line(g,y + gap,"fuel",String.format(Locale.ROOT,"%.1f",menu.value(2) / 2.0),menu.value(3));
        line(g,y + 2 * gap,"consumption",asteroid ? 0 : menu.value(0) * 10);
        line(g,y + 3 * gap,"altitude",String.format(Locale.ROOT,"%.2f",menu.value(5) / 100.0));
        if (asteroid) {
            g.drawString(font, Component.translatable("gui.orionstech.mining.drills", menu.miningDrills()), 190, y + 4 * gap,
                    menu.miningDrills() == 0 ? 0xFF7878 : 0x8DE0AE, false);
        } else line(g,y + 4 * gap,"max_flight",String.format(Locale.ROOT,"%.1f",menu.value(11) / 100.0));
        line(g,y + 5 * gap,"speed",String.format(Locale.ROOT,"%.2f",menu.value(6) / 100.0));
        String phase = RocketFlight.Phase.values()[Math.clamp(menu.value(4),0,RocketFlight.Phase.values().length - 1)].name().toLowerCase(Locale.ROOT);
        line(g,y + 6 * gap,"phase",Component.translatable("gui.spaced_core.rocket.phase." + phase));
        if (menu.value(0) > menu.value(1) * RocketFlight.BLOCKS_PER_ENGINE) {
            g.drawWordWrap(font, Component.translatable("gui.spaced_core.rocket.overweight"),
                    190, compact ? 122 : tanks ? 141 : 163, imageWidth - 202, 0xF0AF88);
        }
        line(g,compact ? 111 : tanks ? 128 : 186,"oxygen",menu.value(8),menu.value(9));
        if (menu.fluidTankGroupCount() > 0) {
            g.drawString(font,Component.translatable("gui.spaced_core.rocket.fluid_tanks"),190,menu.fluidStartY() - 13,0xD5D8DF,false);
            for (int group = menu.firstFluidGroup(); group < menu.firstFluidGroup() + menu.visibleFluidRows(); group++) {
                var text = Component.translatable("gui.spaced_core.rocket.fluid_tank_group", group + 1,
                        menu.fluidStack(group).getAmount(), menu.fluidCapacity(group));
                int width = (fluidBar.scrollable() ? fluidBar.x : imageWidth - 6) - 232;
                g.drawString(font, font.plainSubstrByWidth(text.getString(), width), 230, menu.fluidSlotY(group) + 3, 0xA5E2C3, false);
            }
        }
        g.drawString(font,playerInventoryTitle,12,menu.playerInventoryStartY() - 12,0xBFC5CE,false);
    }
    private void line(GuiGraphics g, int y, String key, Object... values) { g.drawString(font,Component.translatable("gui.spaced_core.rocket." + key,values),190,y,0xD5D8DF,false); }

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
            g.fill(left, topPos + y, left + BAR_WIDTH, topPos + y + height(), 0xFF080B10);
            g.fill(left + 1, top, left + BAR_WIDTH - 1, bottom, active ? 0xFF89C6E9 : 0xFF60778B);
            g.fill(left + 1, top, left + BAR_WIDTH - 1, top + 1, 0xFFB3D4E5);
            int mid = (top + bottom) / 2;
            for (int dy = -2; dy <= 2; dy += 2) g.fill(left + 3, mid + dy, left + 7, mid + dy + 1, 0xFF233441);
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

    private static void drawSlot(GuiGraphics g,int x,int y) { g.fill(x,y,x+18,y+18,0xFF0B0D11); g.fill(x+1,y+1,x+17,y+17,0xFF505761); g.fill(x+2,y+2,x+16,y+16,0xFF1B1F26); }
    private void drawFluidSlot(GuiGraphics g,int x,int y,FluidStack stack,float ratio,int mouseX,int mouseY) {
        ModGuiStyle.fluidSlot(g, x, y);
        if (!stack.isEmpty()) drawFluid(g, stack, x + 1, y + 1, 14, 14, ratio);
        if (mouseX >= x && mouseX < x+16 && mouseY >= y && mouseY < y+16) g.fill(x,y,x+16,y+16,0x66FFFFFF);
    }
    private boolean overFluidTank(int group,double x,double y) { return over(x,y,menu.fluidSlotX(group),menu.fluidSlotY(group)); }
    private boolean overFluidFilter(int group,double x,double y) { return over(x,y,menu.fluidFilterX(group),menu.fluidFilterY(group)); }
    private boolean over(double x,double y,int slotX,int slotY) { return x >= leftPos+slotX && x < leftPos+slotX+16 && y >= topPos+slotY && y < topPos+slotY+16; }
    private static void drawFluid(GuiGraphics g,FluidStack stack,int x,int y,int width,int height,float ratio) {
        IClientFluidTypeExtensions ext = IClientFluidTypeExtensions.of(stack.getFluid()); ResourceLocation texture = ext.getStillTexture(stack);
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(texture == null ? WATER_STILL : texture);
        int tint=ext.getTintColor(stack); float alpha=((tint>>>24)&255)/255F;
        g.setColor(((tint>>16)&255)/255F,((tint>>8)&255)/255F,(tint&255)/255F,alpha<=0?1F:alpha);
        int filled=Math.max(1,Math.round(height*Math.clamp(ratio,0F,1F))); g.blit(x,y+height-filled,0,width,filled,sprite); g.setColor(1F,1F,1F,1F);
    }
}
