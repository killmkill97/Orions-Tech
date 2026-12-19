package dev.spacedcore.client;

import dev.oriontech.neoforge.client.ModGuiStyle;
import dev.spacedcore.block.entity.FluidTankBlockEntity;
import dev.spacedcore.menu.FluidTankMenu;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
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

/** The filter box accepts an EMI fluid drag; right-clicking it clears the filter. */
public final class FluidTankScreen extends AbstractContainerScreen<FluidTankMenu> {
    private static final ResourceLocation WATER_STILL = ResourceLocation.withDefaultNamespace("block/water_still");
    private static final int TANK_X = 80, TANK_Y = 28, FILTER_X = 80, FILTER_Y = 74, SLOT_SIZE = 16;

    public FluidTankScreen(FluidTankMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 186;
        titleLabelX = 8;
        titleLabelY = 8;
        inventoryLabelY = 96;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xEE171A20);
        g.fill(leftPos + 4, topPos + 4, leftPos + imageWidth - 4, topPos + imageHeight - 4, 0xFF2B3038);
        drawFluidSlot(g, leftPos + TANK_X, topPos + TANK_Y, menu.fluidStack(),
                menu.fluidStack().getAmount() / (float) menu.capacity(), mouseX, mouseY);
        drawFluidSlot(g, leftPos + FILTER_X, topPos + FILTER_Y, menu.filterStack(), 1F, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, 0xFFFFFF, false);
        g.drawCenteredString(font, Component.translatable("screen.spaced_core.fluid_tank.fluid_slot"), imageWidth / 2, 18, 0xFFFFFF);
        FluidStack stored = menu.fluidStack();
        g.drawCenteredString(font, stored.isEmpty()
                ? Component.translatable("screen.spaced_core.fluid_tank.capacity", menu.capacity())
                : Component.translatable("screen.spaced_core.fluid_tank.stored", stored.getAmount(), menu.capacity(), stored.getHoverName()),
                imageWidth / 2, 54, 0x80C8FF);
        g.drawCenteredString(font, Component.translatable("screen.spaced_core.fluid_tank.filter"), imageWidth / 2, 64, 0xC7D5E0);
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
    private void drawFluidSlot(GuiGraphics g, int x, int y, FluidStack stack, float ratio, int mouseX, int mouseY) {
        ModGuiStyle.fluidSlot(g, x, y);
        if (!stack.isEmpty()) drawFluid(g, stack, x + 1, y + 1, 14, 14, ratio);
        if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) g.fill(x,y,x + 16,y + 16,0x66FFFFFF);
    }
    private static void drawFluid(GuiGraphics g, FluidStack stack, int x, int y, int width, int height, float ratio) {
        IClientFluidTypeExtensions ext = IClientFluidTypeExtensions.of(stack.getFluid());
        ResourceLocation texture = ext.getStillTexture(stack);
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(texture == null ? WATER_STILL : texture);
        int tint = ext.getTintColor(stack);
        float a = ((tint >>> 24) & 255) / 255F;
        g.setColor(((tint >> 16) & 255) / 255F, ((tint >> 8) & 255) / 255F, (tint & 255) / 255F, a <= 0 ? 1F : a);
        int filled = Math.max(1, Math.round(height * Math.clamp(ratio, 0F, 1F)));
        g.blit(x, y + height - filled, 0, width, filled, sprite);
        g.setColor(1F,1F,1F,1F);
    }
}
