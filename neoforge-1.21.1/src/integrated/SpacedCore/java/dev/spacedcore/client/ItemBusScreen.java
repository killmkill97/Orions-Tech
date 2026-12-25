package dev.spacedcore.client;

import dev.spacedcore.menu.ItemBusMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.lwjgl.glfw.GLFW;

public final class ItemBusScreen extends AbstractContainerScreen<ItemBusMenu> {
    private Button previousPageButton;
    private Button nextPageButton;
    private EditBox pageBox;

    public ItemBusScreen(ItemBusMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = menu.imageHeight();
        this.titleLabelX = 8;
        this.titleLabelY = 8;
        this.inventoryLabelY = menu.inventoryStartY() - 12;
    }

    @Override
    protected void init() {
        super.init();
        if (menu.pageCount() == 1) return;
        int buttonY = this.topPos + this.menu.busStartY() - 20;
        int centerX = this.leftPos + this.imageWidth / 2;
        this.previousPageButton = this.addRenderableWidget(Button.builder(
                        Component.literal("<"),
                        button -> this.sendRelativePageButton(false)
                )
                .bounds(centerX - 56, buttonY, 20, 18)
                .build());
        this.pageBox = this.addRenderableWidget(new EditBox(
                this.font,
                centerX - 24,
                buttonY,
                48,
                18,
                Component.translatable("screen.spaced_core.item_bus.page_input")
        ));
        this.pageBox.setFilter(value -> value.isEmpty() || value.chars().allMatch(Character::isDigit));
        this.pageBox.setMaxLength(9);
        this.nextPageButton = this.addRenderableWidget(Button.builder(
                        Component.literal(">"),
                        button -> this.sendRelativePageButton(true)
                )
                .bounds(centerX + 60, buttonY, 20, 18)
                .build());
        this.updatePageButtons();
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        SpaceGui.panel(guiGraphics, menu, leftPos, topPos, imageWidth, imageHeight);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, SpaceGui.TEXT, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, SpaceGui.TEXT, false);
        if (menu.pageCount() > 1) {
            graphics.drawString(font, "/ " + menu.pageCount(), imageWidth / 2 + 28, menu.busStartY() - 15, SpaceGui.TEXT, false);
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.updatePageButtons();
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTooltip(guiGraphics, mouseX, mouseY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.pageBox != null && this.pageBox.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                this.jumpToTypedPage();
                return true;
            }
            if (this.pageBox.keyPressed(keyCode, scanCode, modifiers)) {
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (this.pageBox != null && this.pageBox.isFocused()
                && this.pageBox.charTyped(codePoint, modifiers)) {
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    private void sendRelativePageButton(boolean next) {
        int buttonId;
        if (Screen.hasControlDown()) {
            buttonId = next
                    ? ItemBusMenu.BUTTON_NEXT_100_PAGES
                    : ItemBusMenu.BUTTON_PREVIOUS_100_PAGES;
        } else if (Screen.hasShiftDown()) {
            buttonId = next
                    ? ItemBusMenu.BUTTON_NEXT_10_PAGES
                    : ItemBusMenu.BUTTON_PREVIOUS_10_PAGES;
        } else {
            buttonId = next
                    ? ItemBusMenu.BUTTON_NEXT_PAGE
                    : ItemBusMenu.BUTTON_PREVIOUS_PAGE;
        }
        this.sendPageButton(buttonId);
    }

    private void jumpToTypedPage() {
        if (this.pageBox == null) {
            return;
        }
        try {
            int requestedPage = Integer.parseInt(this.pageBox.getValue());
            int zeroBasedPage = Math.max(1, requestedPage) - 1;
            this.sendPageButton(ItemBusMenu.BUTTON_JUMP_TO_PAGE_BASE + zeroBasedPage);
            this.pageBox.setFocused(false);
        } catch (NumberFormatException ignored) {
            this.syncPageBox();
        }
    }

    private void sendPageButton(int buttonId) {
        if (this.minecraft == null || this.minecraft.player == null || this.minecraft.gameMode == null) {
            return;
        }
        if (this.menu.clickMenuButton(this.minecraft.player, buttonId)) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, buttonId);
        }
        this.updatePageButtons();
    }

    private void updatePageButtons() {
        this.syncPageBox();
        if (this.previousPageButton != null) {
            this.previousPageButton.active = this.menu.hasPreviousPage();
        }
        if (this.nextPageButton != null) {
            this.nextPageButton.active = this.menu.hasNextPage();
        }
    }

    private void syncPageBox() {
        if (this.pageBox != null && !this.pageBox.isFocused()) {
            this.pageBox.setValue(Integer.toString(this.menu.currentPage() + 1));
        }
    }
}
