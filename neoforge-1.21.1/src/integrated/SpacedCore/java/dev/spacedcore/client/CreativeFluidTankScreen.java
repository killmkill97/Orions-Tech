package dev.spacedcore.client;

import dev.spacedcore.menu.CreativeFluidTankMenu;
import dev.spacedcore.registry.NFContent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.fluids.FluidStack;

public final class CreativeFluidTankScreen extends AbstractContainerScreen<CreativeFluidTankMenu> {
    private static final int LIST_X = 14;
    private static final int LIST_Y = 38;
    private static final int LIST_WIDTH = 148;
    private static final int ROW_HEIGHT = 14;
    private static final int VISIBLE_ROWS = 7;
    private static final int SCROLLBAR_WIDTH = 4;
    private static final int SCROLLBAR_GAP = 4;
    private static final int SELECTED_COLOR = 0xFF32677C;
    private static final int HOVER_COLOR = 0x44FFFFFF;
    private static final int ROW_COLOR = 0xFF151B24;
    private final List<FluidEntry> fluids = availableFluids();
    private int scroll;
    private boolean draggingScrollbar;

    public CreativeFluidTankScreen(CreativeFluidTankMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 154;
        this.titleLabelX = 8;
        this.titleLabelY = 8;
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        SpaceGui.panel(guiGraphics, menu, leftPos, topPos, imageWidth, imageHeight);

        int startX = this.leftPos + LIST_X;
        int startY = this.topPos + LIST_Y;
        Fluid selected = this.menu.selectedFluid();
        for (int row = 0; row < VISIBLE_ROWS; row++) {
            int index = this.scroll + row;
            if (index >= this.fluids.size()) {
                break;
            }
            int y = startY + row * ROW_HEIGHT;
            FluidEntry entry = this.fluids.get(index);
            int color = entry.fluid() == selected ? SELECTED_COLOR : ROW_COLOR;
            guiGraphics.fill(startX, y, startX + LIST_WIDTH, y + ROW_HEIGHT - 1, color);
            if (isMouseOverRow(mouseX, mouseY, row)) {
                guiGraphics.fill(startX, y, startX + LIST_WIDTH, y + ROW_HEIGHT - 1, HOVER_COLOR);
            }
            String name = fluidName(entry.fluid()).getString();
            guiGraphics.drawString(font, font.plainSubstrByWidth(name, LIST_WIDTH - 8), startX + 4, y + 3, 0xFFFFFF, false);
        }

        if (this.fluids.size() > VISIBLE_ROWS) {
            guiGraphics.fill(scrollbarX(), scrollbarY(), scrollbarX() + SCROLLBAR_WIDTH, scrollbarY() + scrollbarHeight(), 0xFF10131A);
            guiGraphics.fill(scrollbarX(), thumbY(), scrollbarX() + SCROLLBAR_WIDTH, thumbY() + thumbHeight(), 0xFF80C8FF);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, SpaceGui.TEXT, false);
        SpaceGui.centered(guiGraphics, font, Component.translatable("screen.spaced_core.creative_fluid_tank.selected",
                fluidName(menu.selectedFluid())), 22);
        guiGraphics.drawString(
                this.font,
                Component.translatable("screen.spaced_core.creative_fluid_tank.hint"),
                8,
                136,
                SpaceGui.TEXT,
                false
        );
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        int row = rowAt(mouseX, mouseY);
        if (row >= 0 && scroll + row < fluids.size()) {
            var name = fluidName(fluids.get(scroll + row).fluid());
            if (font.width(name) > LIST_WIDTH - 8) {
                guiGraphics.renderTooltip(font, name, mouseX, mouseY);
                return;
            }
        }
        this.renderTooltip(guiGraphics, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (isMouseOverScrollbar(mouseX, mouseY)) {
                this.draggingScrollbar = true;
                setScrollFromMouse(mouseY);
                return true;
            }
            int row = rowAt(mouseX, mouseY);
            if (row >= 0) {
                int index = this.scroll + row;
                if (index >= 0 && index < this.fluids.size() && this.minecraft != null && this.minecraft.gameMode != null) {
                    this.minecraft.gameMode.handleInventoryButtonClick(
                            this.menu.containerId,
                            CreativeFluidTankMenu.BUTTON_SELECT_FLUID_BASE + this.fluids.get(index).clientId()
                    );
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && this.draggingScrollbar) {
            setScrollFromMouse(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && this.draggingScrollbar) {
            this.draggingScrollbar = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (isMouseOverList(mouseX, mouseY)) {
            this.scroll = Math.max(0, Math.min(maxScroll(), this.scroll - (int)Math.signum(scrollY)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private boolean isMouseOverList(double mouseX, double mouseY) {
        return mouseX >= this.leftPos + LIST_X
                && mouseX < this.leftPos + LIST_X + LIST_WIDTH
                && mouseY >= this.topPos + LIST_Y
                && mouseY < this.topPos + LIST_Y + ROW_HEIGHT * VISIBLE_ROWS;
    }

    private int rowAt(double mouseX, double mouseY) {
        if (!isMouseOverList(mouseX, mouseY)) {
            return -1;
        }
        return (int)((mouseY - (this.topPos + LIST_Y)) / ROW_HEIGHT);
    }

    private boolean isMouseOverRow(double mouseX, double mouseY, int row) {
        return this.rowAt(mouseX, mouseY) == row;
    }

    private int maxScroll() {
        return Math.max(0, this.fluids.size() - VISIBLE_ROWS);
    }

    private int scrollbarX() {
        return this.leftPos + LIST_X + LIST_WIDTH + SCROLLBAR_GAP;
    }

    private int scrollbarY() {
        return this.topPos + LIST_Y;
    }

    private int scrollbarHeight() {
        return ROW_HEIGHT * VISIBLE_ROWS - 1;
    }

    private int thumbHeight() {
        if (this.fluids.size() <= VISIBLE_ROWS) {
            return scrollbarHeight();
        }
        return Math.max(8, scrollbarHeight() * VISIBLE_ROWS / this.fluids.size());
    }

    private int thumbY() {
        int maxScroll = maxScroll();
        int movableHeight = scrollbarHeight() - thumbHeight();
        return scrollbarY() + (maxScroll == 0 ? 0 : movableHeight * this.scroll / maxScroll);
    }

    private boolean isMouseOverScrollbar(double mouseX, double mouseY) {
        return this.fluids.size() > VISIBLE_ROWS
                && mouseX >= scrollbarX()
                && mouseX < scrollbarX() + SCROLLBAR_WIDTH
                && mouseY >= scrollbarY()
                && mouseY < scrollbarY() + scrollbarHeight();
    }

    private void setScrollFromMouse(double mouseY) {
        int maxScroll = maxScroll();
        int movableHeight = scrollbarHeight() - thumbHeight();
        if (maxScroll <= 0 || movableHeight <= 0) {
            this.scroll = 0;
            return;
        }
        double thumbCenter = mouseY - scrollbarY() - thumbHeight() / 2.0D;
        int nextScroll = (int)Math.round(thumbCenter * maxScroll / movableHeight);
        this.scroll = Math.max(0, Math.min(maxScroll, nextScroll));
    }

    private static Component fluidName(Fluid fluid) {
        if (fluid == Fluids.EMPTY) {
            return Component.translatable("fluid.spaced_core.empty");
        }
        return new FluidStack(fluid, 1_000).getHoverName();
    }

    private static List<FluidEntry> availableFluids() {
        List<FluidEntry> entries = new ArrayList<>();
        BuiltInRegistries.FLUID.forEach(fluid -> {
            // Flowing variants are implementation details; show each selectable source fluid once.
            if (fluid != Fluids.EMPTY && fluid.defaultFluidState().isSource()) {
                addFluid(entries, fluid);
            }
        });
        entries.sort(Comparator
                .comparing((FluidEntry entry) -> fluidName(entry.fluid()).getString(), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(entry -> BuiltInRegistries.FLUID.getKey(entry.fluid()).toString()));
        return List.copyOf(entries);
    }

    private static void addFluid(List<FluidEntry> entries, Fluid fluid) {
        int id = BuiltInRegistries.FLUID.getId(fluid);
        if (id > 0 && entries.stream().noneMatch(entry -> entry.fluid() == fluid)) {
            entries.add(new FluidEntry(fluid, id));
        }
    }

    private record FluidEntry(Fluid fluid, int clientId) {
    }
}
