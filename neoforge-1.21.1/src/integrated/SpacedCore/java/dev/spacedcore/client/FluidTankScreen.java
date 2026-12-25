package dev.spacedcore.client;

import dev.spacedcore.menu.FluidTankMenu;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

/** The filter box accepts an EMI fluid drag; right-clicking it clears the filter. */
public final class FluidTankScreen extends AbstractContainerScreen<FluidTankMenu> {
    private static final int TANK_X = 80, TANK_Y = 28, FILTER_X = 80, FILTER_Y = 74, SLOT_SIZE = 16;

    public FluidTankScreen(FluidTankMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 186;
        titleLabelX = 8;
        titleLabelY = 8;
        inventoryLabelY = 92;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        SpaceGui.panel(g, menu, leftPos, topPos, imageWidth, imageHeight);
        SpaceGui.fluidSlot(g, leftPos + TANK_X, topPos + TANK_Y, menu.fluidStack(),
                false, overTank(mouseX, mouseY));
        SpaceGui.fluidSlot(g, filterSlotLeft(), filterSlotTop(), menu.filterStack(), true, overFilter(mouseX, mouseY));
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, SpaceGui.TEXT, false);
        SpaceGui.tankLabels(g, font, menu.fluidStack(), menu.capacity());
        g.drawString(font, Component.translatable("screen.spaced_core.fluid_tank.filter"), 8, 78, SpaceGui.TEXT, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, SpaceGui.TEXT, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (overTank(mouseX, mouseY)) {
            FluidStack stack = menu.fluidStack();
            g.renderComponentTooltip(font, stack.isEmpty()
                    ? List.of(Component.translatable("screen.spaced_core.fluid_tank.capacity", menu.capacity()))
                    : List.of(stack.getHoverName(), Component.translatable("screen.spaced_core.fluid_tank.tooltip_amount", stack.getAmount(), menu.capacity()).withStyle(ChatFormatting.GRAY), Component.translatable("screen.spaced_core.fluid_hatch.bucket_hint").withStyle(ChatFormatting.DARK_GRAY)), mouseX, mouseY);
        } else if (overFilter(mouseX, mouseY)) {
            FluidStack filter = menu.filterStack();
            g.renderComponentTooltip(font, filter.isEmpty()
                    ? List.of(Component.translatable("screen.spaced_core.fluid_tank.filter.empty"))
                    : List.of(Component.translatable("screen.spaced_core.fluid_tank.filter.value", filter.getHoverName()), Component.translatable("screen.spaced_core.fluid_tank.filter.clear").withStyle(ChatFormatting.DARK_GRAY)), mouseX, mouseY);
        } else renderTooltip(g, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (minecraft == null || minecraft.gameMode == null) return super.mouseClicked(mouseX, mouseY, button);
        if (button == 1 && overFilter(mouseX, mouseY)) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, FluidTankMenu.BUTTON_CLEAR_FILTER);
            return true;
        }
        if ((button == 0 || button == 1) && overTank(mouseX, mouseY)) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, FluidTankMenu.BUTTON_TANK_CLICK);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    public int filterSlotLeft() { return leftPos + FILTER_X; }
    public int filterSlotTop() { return topPos + FILTER_Y; }
    public int filterSlotSize() { return SLOT_SIZE; }
    public void setFilterFromRecipeViewer(Fluid fluid) {
        if (fluid != null && fluid != Fluids.EMPTY && minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, FluidTankMenu.setFilterButtonId(fluid));
        }
    }

    private boolean overTank(double x, double y) { return over(x, y, TANK_X, TANK_Y); }
    private boolean overFilter(double x, double y) { return over(x, y, FILTER_X, FILTER_Y); }
    private boolean over(double x, double y, int slotX, int slotY) {
        return x >= leftPos + slotX && x < leftPos + slotX + SLOT_SIZE && y >= topPos + slotY && y < topPos + slotY + SLOT_SIZE;
    }
}
