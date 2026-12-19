package dev.kmutliblock.client;

import dev.oriontech.neoforge.client.FluidSlotFilterClient;

import dev.oriontech.neoforge.client.ModGuiStyle;
import dev.kmutliblock.menu.FluidHatchMenu;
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

public final class FluidHatchScreen extends AbstractContainerScreen<FluidHatchMenu> {
    private static final ResourceLocation WATER_STILL =
            ResourceLocation.withDefaultNamespace("block/water_still");
    private static final int TANK_X_OFFSET = 80;
    private static final int TANK_Y_OFFSET = 28;
    private static final int TANK_SIZE = 16;
    private static final int FILTER_X_OFFSET = 80;
    private static final int FILTER_Y_OFFSET = 74;
    private static final int FILTER_SIZE = 16;
    private static final int HOVER_MASK_COLOR = 0x66FFFFFF;

    public FluidHatchScreen(FluidHatchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 186;
        this.titleLabelX = 8;
        this.titleLabelY = 8;
        this.inventoryLabelY = 96;
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        MachineGuiStyle.panel(guiGraphics, this.leftPos, this.topPos, this.imageWidth, this.imageHeight);

        MachineGuiStyle.slots(guiGraphics, this.menu, this.leftPos, this.topPos);
        int tankX = this.leftPos + TANK_X_OFFSET;
        int tankY = this.topPos + TANK_Y_OFFSET;
        ModGuiStyle.fluidSlot(guiGraphics, tankX, tankY);
        FluidStack displayedFluid = this.menu.fluidStack();
        if (!displayedFluid.isEmpty()) {
            this.drawFluidStack(guiGraphics, displayedFluid, tankX + 1, tankY + 1, 14, 14, 1.0F);
            guiGraphics.fill(tankX + 1, tankY + 1, tankX + 15, tankY + 15, 0x22000000);
        }
        if (this.isMouseOverTank(mouseX, mouseY)) {
            guiGraphics.fill(tankX, tankY, tankX + TANK_SIZE, tankY + TANK_SIZE, HOVER_MASK_COLOR);
        }

        if (this.menu.isOutputHatch()) {
            int filterX = this.leftPos + FILTER_X_OFFSET;
            int filterY = this.topPos + FILTER_Y_OFFSET;
            ModGuiStyle.fluidSlot(guiGraphics, filterX, filterY);
            FluidStack filter = this.menu.filterFluidStack();
            if (!filter.isEmpty()) {
                dev.oriontech.neoforge.client.FluidTankScreen.drawFluid(guiGraphics, filter, filterX + 1, filterY + 1, 14, 14, 1, 0.48F);
                dev.oriontech.neoforge.client.SlotFilterClient.outline(guiGraphics, filterX, filterY, 2, false);
            }
            if (this.isMouseOverFilter(mouseX, mouseY)) {
                guiGraphics.fill(filterX, filterY, filterX + FILTER_SIZE, filterY + FILTER_SIZE, HOVER_MASK_COLOR);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, MachineGuiStyle.TEXT_COLOR, false);
        MachineGuiStyle.centeredText(guiGraphics,
                this.font,
                Component.translatable("screen.kmutliblock.fluid_hatch.fluid_slot"),
                this.imageWidth / 2,
                18,
                MachineGuiStyle.TEXT_COLOR
        );
        var amount = this.menu.fluidStack().isEmpty()
                        ? Component.translatable("screen.kmutliblock.fluid_hatch.capacity", this.menu.capacityMb())
                        : Component.translatable(
                                "screen.kmutliblock.fluid_hatch.stored",
                                this.menu.fluidStack().getAmount(),
                                this.menu.capacityMb(),
                                this.menu.fluidStack().getHoverName()
                );
        float scale = Math.min(1f, (this.imageWidth - 12f) / Math.max(1, this.font.width(amount)));
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(this.imageWidth / 2f, 54, 0);
        guiGraphics.pose().scale(scale, scale, 1f);
        MachineGuiStyle.centeredText(guiGraphics, this.font, amount, 0, 0, MachineGuiStyle.TEXT_COLOR);
        guiGraphics.pose().popPose();
        if (this.menu.isOutputHatch()) {
            MachineGuiStyle.centeredText(guiGraphics,
                    this.font,
                    Component.translatable("screen.kmutliblock.fluid_hatch.output_filter"),
                    this.imageWidth / 2,
                    64,
                    MachineGuiStyle.TEXT_COLOR
            );
        }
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
        if (this.menu.isOutputHatch() && this.isMouseOverFilter(mouseX, mouseY) && (button == 0 || button == 1)) {
            if (this.minecraft != null && this.minecraft.gameMode != null) {
                this.minecraft.gameMode.handleInventoryButtonClick(
                        this.menu.containerId,
                        button == 0 ? FluidHatchMenu.BUTTON_SAMPLE_FILTER : FluidHatchMenu.BUTTON_CLEAR_FILTER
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

    public boolean isMouseOverFilter(double mouseX, double mouseY) {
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
                    FluidSlotFilterClient.tooltip(this, 0, List.of(Component.translatable("screen.kmutliblock.fluid_hatch.capacity", this.menu.capacityMb()))),
                    mouseX,
                    mouseY
            );
            return true;
        }
        guiGraphics.renderComponentTooltip(
                this.font,
                FluidSlotFilterClient.tooltip(this, 0, List.of(
                        stack.getHoverName(),
                        Component.translatable(
                                "screen.kmutliblock.fluid_hatch.tooltip_amount",
                                stack.getAmount(),
                                this.menu.capacityMb()
                        ).withStyle(ChatFormatting.GRAY),
                        Component.translatable(
                                "screen.kmutliblock.fluid_hatch.bucket_hint"
                        ).withStyle(ChatFormatting.DARK_GRAY)
                )),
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
                    List.of(Component.translatable("screen.kmutliblock.fluid_hatch.output_filter.empty")),
                    mouseX,
                    mouseY
            );
        } else {
            guiGraphics.renderComponentTooltip(
                    this.font,
                    List.of(
                            Component.translatable(
                                    "screen.kmutliblock.fluid_hatch.output_filter.value",
                                    filter.getHoverName()
                            ),
                            Component.translatable(
                                    "screen.kmutliblock.fluid_hatch.output_filter.clear"
                            ).withStyle(ChatFormatting.DARK_GRAY)
                    ),
                    mouseX,
                    mouseY
            );
        }
        return true;
    }

    private void drawFluidStack(
            GuiGraphics graphics,
            FluidStack stack,
            int x,
            int y,
            int width,
            int height,
            float fillRatio
    ) {
        if (stack.isEmpty() || fillRatio <= 0.0F) {
            return;
        }
        IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(stack.getFluid());
        ResourceLocation texture = extensions.getStillTexture(stack);
        if (texture == null) {
            texture = WATER_STILL;
        }
        TextureAtlasSprite sprite = Minecraft.getInstance()
                .getTextureAtlas(TextureAtlas.LOCATION_BLOCKS)
                .apply(texture);
        int tint = extensions.getTintColor(stack);
        float alpha = ((tint >>> 24) & 0xFF) / 255.0F;
        if (alpha <= 0.0F) {
            alpha = 1.0F;
        }
        float red = ((tint >> 16) & 0xFF) / 255.0F;
        float green = ((tint >> 8) & 0xFF) / 255.0F;
        float blue = (tint & 0xFF) / 255.0F;
        int filledHeight = Math.max(1, Math.round(height * Math.max(0.0F, Math.min(1.0F, fillRatio))));
        graphics.setColor(red, green, blue, alpha);
        graphics.blit(x, y + height - filledHeight, 0, width, filledHeight, sprite);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
