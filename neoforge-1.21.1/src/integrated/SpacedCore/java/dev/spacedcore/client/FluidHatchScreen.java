package dev.spacedcore.client;

import dev.spacedcore.menu.FluidHatchMenu;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

public final class FluidHatchScreen extends AbstractContainerScreen<FluidHatchMenu> {
    private static final int TANK_X_OFFSET = 80;
    private static final int TANK_Y_OFFSET = 28;
    private static final int TANK_SIZE = 16;
    private static final int FILTER_X_OFFSET = 80;
    private static final int FILTER_Y_OFFSET = 74;
    private static final int FILTER_SIZE = 16;

    public FluidHatchScreen(FluidHatchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 186;
        this.titleLabelX = 8;
        this.titleLabelY = 8;
        this.inventoryLabelY = 92;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        SpaceGui.panel(g, menu, leftPos, topPos, imageWidth, imageHeight);
        SpaceGui.fluidSlot(g, leftPos + TANK_X_OFFSET, topPos + TANK_Y_OFFSET, menu.fluidStack(),
                false, isMouseOverTank(mouseX, mouseY));
        if (menu.isOutputHatch()) {
            SpaceGui.fluidSlot(g, filterSlotLeft(), filterSlotTop(), menu.filterFluidStack(),
                    true, isMouseOverFilter(mouseX, mouseY));
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, SpaceGui.TEXT, false);
        SpaceGui.tankLabels(g, font, menu.fluidStack(), menu.capacityMb());
        if (menu.isOutputHatch()) g.drawString(font, Component.translatable("screen.spaced_core.fluid_hatch.output_filter"), 8, 78, SpaceGui.TEXT, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, SpaceGui.TEXT, false);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        if (this.renderTankTooltip(guiGraphics, mouseX, mouseY)) {
            return;
        }
        if (this.renderFilterTooltip(guiGraphics, mouseX, mouseY)) {
            return;
        }
        this.renderTooltip(guiGraphics, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.menu.isOutputHatch() && this.isMouseOverFilter(mouseX, mouseY) && button == 1) {
            if (this.minecraft != null && this.minecraft.gameMode != null) {
                this.minecraft.gameMode.handleInventoryButtonClick(
                        this.menu.containerId,
                        FluidHatchMenu.BUTTON_CLEAR_FILTER
                );
                return true;
            }
        }
        if ((button == 0 || button == 1) && this.isMouseOverTank(mouseX, mouseY)) {
            if (this.minecraft != null && this.minecraft.gameMode != null) {
                this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, FluidHatchMenu.BUTTON_TANK_CLICK);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    public boolean isOutputHatch() {
        return this.menu.isOutputHatch();
    }

    public int filterSlotLeft() {
        return this.leftPos + FILTER_X_OFFSET;
    }

    public int filterSlotTop() {
        return this.topPos + FILTER_Y_OFFSET;
    }

    public int filterSlotSize() {
        return FILTER_SIZE;
    }

    /** Called by optional recipe-viewer integrations after a fluid is dropped on the filter slot. */
    public void setFilterFromRecipeViewer(Fluid fluid) {
        if (fluid == null || fluid == Fluids.EMPTY || this.minecraft == null || this.minecraft.gameMode == null) {
            return;
        }
        this.minecraft.gameMode.handleInventoryButtonClick(
                this.menu.containerId,
                FluidHatchMenu.setFilterButtonId(fluid)
        );
    }

    private boolean isMouseOverTank(double mouseX, double mouseY) {
        int tankX = this.leftPos + TANK_X_OFFSET;
        int tankY = this.topPos + TANK_Y_OFFSET;
        return mouseX >= tankX
                && mouseX < tankX + TANK_SIZE
                && mouseY >= tankY
                && mouseY < tankY + TANK_SIZE;
    }

    private boolean isMouseOverFilter(double mouseX, double mouseY) {
        int filterX = this.leftPos + FILTER_X_OFFSET;
        int filterY = this.topPos + FILTER_Y_OFFSET;
        return mouseX >= filterX
                && mouseX < filterX + FILTER_SIZE
                && mouseY >= filterY
                && mouseY < filterY + FILTER_SIZE;
    }

    private boolean renderTankTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        if (!this.isMouseOverTank(mouseX, mouseY)) {
            return false;
        }
        FluidStack stack = this.menu.fluidStack();
        if (stack.isEmpty()) {
            guiGraphics.renderComponentTooltip(
                    this.font,
                    List.of(Component.translatable("screen.spaced_core.fluid_hatch.capacity", this.menu.capacityMb())),
                    mouseX,
                    mouseY
            );
            return true;
        }
        guiGraphics.renderComponentTooltip(
                this.font,
                List.of(
                        stack.getHoverName(),
                        Component.translatable(
                                "screen.spaced_core.fluid_hatch.tooltip_amount",
                                stack.getAmount(),
                                this.menu.capacityMb()
                        ).withStyle(ChatFormatting.GRAY),
                        Component.translatable(
                                "screen.spaced_core.fluid_hatch.bucket_hint"
                        ).withStyle(ChatFormatting.DARK_GRAY)
                ),
                mouseX,
                mouseY
        );
        return true;
    }

    private boolean renderFilterTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        if (!this.menu.isOutputHatch() || !this.isMouseOverFilter(mouseX, mouseY)) {
            return false;
        }
        FluidStack filter = this.menu.filterFluidStack();
        if (filter.isEmpty()) {
            guiGraphics.renderComponentTooltip(
                    this.font,
                    List.of(Component.translatable("screen.spaced_core.fluid_hatch.output_filter.empty")),
                    mouseX,
                    mouseY
            );
        } else {
            guiGraphics.renderComponentTooltip(
                    this.font,
                    List.of(
                            Component.translatable(
                                    "screen.spaced_core.fluid_hatch.output_filter.value",
                                    filter.getHoverName()
                            ),
                            Component.translatable(
                                    "screen.spaced_core.fluid_hatch.output_filter.clear"
                            ).withStyle(ChatFormatting.DARK_GRAY)
                    ),
                    mouseX,
                    mouseY
            );
        }
        return true;
    }

}
