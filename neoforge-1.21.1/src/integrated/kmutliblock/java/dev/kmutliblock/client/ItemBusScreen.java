package dev.kmutliblock.client;

import dev.kmutliblock.menu.ItemBusMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.lwjgl.glfw.GLFW;

public final class ItemBusScreen extends AbstractContainerScreen<ItemBusMenu> {
    private static final int PAGE_CONTROLS_Y = 20;
    private static final int PAGE_BUTTON_WIDTH = 18;
    private static final int PAGE_BOX_WIDTH = 36;
    private static final int PAGE_CONTROL_GAP = 4;

    private Button previousPageButton;
    private Button nextPageButton;
    private EditBox pageBox;
    private int pageCountLabelX;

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
        if (this.menu.bulkCapacity() > 0) return;
        int buttonY = this.topPos + PAGE_CONTROLS_Y;
        int suffixWidth = this.font.width(Component.literal("/ " + this.menu.pageCount()));
        int groupWidth = PAGE_BUTTON_WIDTH + PAGE_CONTROL_GAP
                + PAGE_BOX_WIDTH + PAGE_CONTROL_GAP
                + suffixWidth + PAGE_CONTROL_GAP
                + PAGE_BUTTON_WIDTH;
        int groupStartX = this.leftPos + (this.imageWidth - groupWidth) / 2;
        int pageBoxX = groupStartX + PAGE_BUTTON_WIDTH + PAGE_CONTROL_GAP;
        this.pageCountLabelX = pageBoxX + PAGE_BOX_WIDTH + PAGE_CONTROL_GAP;
        int nextButtonX = this.pageCountLabelX + suffixWidth + PAGE_CONTROL_GAP;
        this.previousPageButton = this.addRenderableWidget(Button.builder(
                        Component.literal("<"),
                        button -> this.sendRelativePageButton(false)
                )
                .bounds(groupStartX, buttonY, PAGE_BUTTON_WIDTH, 18)
                .build(MachineGuiStyle.MachineButton::new));
        this.pageBox = this.addRenderableWidget(MachineGuiStyle.centeredEditBox(
                this.font,
                pageBoxX,
                buttonY,
                PAGE_BOX_WIDTH,
                18,
                Component.translatable("screen.kmutliblock.item_bus.page_input")
        ));
        this.pageBox.setFilter(value -> value.isEmpty() || value.chars().allMatch(Character::isDigit));
        this.pageBox.setMaxLength(9);
        this.nextPageButton = this.addRenderableWidget(Button.builder(
                        Component.literal(">"),
                        button -> this.sendRelativePageButton(true)
                )
                .bounds(nextButtonX, buttonY, PAGE_BUTTON_WIDTH, 18)
                .build(MachineGuiStyle.MachineButton::new));
        this.updatePageButtons();
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        MachineGuiStyle.panel(guiGraphics, this.leftPos, this.topPos, this.imageWidth, this.imageHeight);
        guiGraphics.fill(this.leftPos + 8, this.topPos + 18,
                this.leftPos + this.imageWidth - 8, this.topPos + 19, 0xFF777777);
        if (this.menu.bulkCapacity() == 0) {
            guiGraphics.fill(this.leftPos + 8, this.topPos + 41,
                    this.leftPos + this.imageWidth - 8, this.topPos + 42, 0xFF777777);
        }

        MachineGuiStyle.slots(guiGraphics, this.menu, this.leftPos, this.topPos);
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, MachineGuiStyle.TEXT_COLOR, false);
        int summaryY = this.menu.inventoryStartY() - 16;
        if (this.menu.bulkCapacity() > 0) {
            this.drawBulkCounts(guiGraphics, summaryY);
            return;
        }
        guiGraphics.drawString(this.font, Component.literal("/ " + this.menu.pageCount()),
                this.pageCountLabelX - this.leftPos, PAGE_CONTROLS_Y + 5,
                MachineGuiStyle.TEXT_COLOR, false);
        Component slotSummary = Component.translatable(
                "screen.kmutliblock.item_bus.slots",
                this.menu.visibleSlotCountOnCurrentPage(),
                this.menu.actualSlotCount()
        );
        guiGraphics.drawString(this.font, slotSummary,
                this.imageWidth - 8 - this.font.width(slotSummary), summaryY,
                MachineGuiStyle.TEXT_COLOR, false);
    }

    private void drawBulkCounts(GuiGraphics graphics, int summaryY) {
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 300);
        graphics.pose().scale(0.5f, 0.5f, 1);
        for (int i = 0; i < this.menu.visibleSlotCount(); i++) {
            int count = this.menu.storedCount(i);
            if (count == 0) continue;
            var slot = this.menu.getSlot(i);
            String label = count < 10000 ? Integer.toString(count) : count / 1000 + "k";
            graphics.drawString(this.font, label, 2 * (slot.x + 16) - this.font.width(label), 2 * (slot.y + 12), 0xFFFFFFFF, true);
        }
        graphics.pose().popPose();
        int slot = this.hoveredSlot == null ? -1 : this.hoveredSlot.index;
        var summary = slot >= 0 && slot < this.menu.visibleSlotCount()
                ? Component.literal(String.format(java.util.Locale.ROOT, "%,d / %,d", this.menu.storedCount(slot), this.menu.bulkCapacity()))
                : Component.translatable("screen.orionstech.super_item_hatch.capacity",
                        String.format(java.util.Locale.ROOT, "%,d", this.menu.bulkCapacity()));
        graphics.drawString(this.font, summary, (this.imageWidth - this.font.width(summary)) / 2, summaryY, MachineGuiStyle.TEXT_COLOR, false);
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
