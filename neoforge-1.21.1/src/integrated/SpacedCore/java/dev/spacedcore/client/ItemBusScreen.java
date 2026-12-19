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
                .bounds(centerX + 36, buttonY, 20, 18)
                .build());
        this.updatePageButtons();
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        guiGraphics.fill(
                this.leftPos,
                this.topPos,
                this.leftPos + this.imageWidth,
                this.topPos + this.imageHeight,
                0xEE171A20
        );
        guiGraphics.fill(
                this.leftPos + 4,
                this.topPos + 4,
                this.leftPos + this.imageWidth - 4,
                this.topPos + this.imageHeight - 4,
                0xFF2B3038
        );

        int slotAreaX = this.leftPos + this.menu.busStartX() - 4;
        int slotAreaY = this.topPos + this.menu.busStartY() - 4;
        int slotAreaSize = this.menu.visibleSideLength() * 18 + 8;
        guiGraphics.fill(slotAreaX, slotAreaY, slotAreaX + slotAreaSize, slotAreaY + slotAreaSize, 0xFF101218);

        for (int row = 0; row < this.menu.visibleSideLength(); row++) {
            for (int column = 0; column < this.menu.visibleSideLength(); column++) {
                int slotIndex = column + row * this.menu.visibleSideLength();
                if (slotIndex >= this.menu.visibleSlotCountOnCurrentPage()) {
                    continue;
                }
                int x = this.leftPos + this.menu.busStartX() + column * 18;
                int y = this.topPos + this.menu.busStartY() + row * 18;
                guiGraphics.fill(x, y, x + 18, y + 18, 0xFF06070A);
                guiGraphics.fill(x + 1, y + 1, x + 17, y + 17, 0xFF2F3540);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xFFFFFF, false);
        guiGraphics.drawCenteredString(
                this.font,
                Component.translatable("screen.spaced_core.item_bus.prototype"),
                this.imageWidth / 2,
                this.menu.inventoryStartY() - 24,
                0x80C8FF
        );
        guiGraphics.drawCenteredString(
                this.font,
                Component.translatable(
                        "screen.spaced_core.item_bus.slots",
                        this.menu.visibleSlotCountOnCurrentPage(),
                        this.menu.actualSlotCount()
                ),
                this.imageWidth / 2,
                this.menu.inventoryStartY() - 13,
                0xB8C8FF
        );
        guiGraphics.drawString(
                this.font,
                Component.literal("/ " + this.menu.pageCount()),
                this.imageWidth / 2 + 28,
                this.menu.busStartY() - 16,
                0xFFFFFF,
                false
        );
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
