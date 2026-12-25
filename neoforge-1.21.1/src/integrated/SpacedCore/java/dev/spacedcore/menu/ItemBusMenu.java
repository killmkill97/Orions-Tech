package dev.spacedcore.menu;

import dev.oriontech.neoforge.hatch.HatchAutomation;

import dev.spacedcore.block.entity.ItemBusBlockEntity;
import dev.spacedcore.registry.NFContent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class ItemBusMenu extends AbstractContainerMenu implements HatchAutomation.Menu {
    private final HatchAutomation automation;
    @Override public HatchAutomation automation() { return automation; }

    public static final int BUTTON_PREVIOUS_PAGE = 0;
    public static final int BUTTON_NEXT_PAGE = 1;
    public static final int BUTTON_PREVIOUS_10_PAGES = 2;
    public static final int BUTTON_NEXT_10_PAGES = 3;
    public static final int BUTTON_PREVIOUS_100_PAGES = 4;
    public static final int BUTTON_NEXT_100_PAGES = 5;
    public static final int BUTTON_JUMP_TO_PAGE_BASE = 1_000;

    private static final int MAX_VISIBLE_SIDE = 8;
    private static final int SLOT_SIZE = 18;
    private static final int BUS_START_Y = 22;

    private final Container container;
    @Nullable
    private final ItemBusBlockEntity itemBus;
    private final int actualSlotCount;
    private final int gridSideLength;
    private final int visibleSideLength;
    private final int visibleSlotCount;
    private final int busStartX;
    private final int inventoryStartY;
    private int currentPage;

    public ItemBusMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, new BusLayout(4, 2));
    }

    public ItemBusMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf data) {
        this(containerId, inventory, readLayout(data));
    }

    public ItemBusMenu(int containerId, Inventory inventory, ItemBusBlockEntity itemBus) {
        this(
                containerId,
                inventory,
                itemBus,
                itemBus,
                new BusLayout(itemBus.getContainerSize(), itemBus.gridSideLength())
        );
    }

    private ItemBusMenu(int containerId, Inventory inventory, BusLayout layout) {
        this(
                containerId,
                inventory,
                new SimpleContainer(visibleSlotCount(layout)),
                null,
                layout
        );
    }

    private ItemBusMenu(
            int containerId,
            Inventory inventory,
            Container container,
            @Nullable ItemBusBlockEntity itemBus,
            BusLayout layout
    ) {
        super(NFContent.ITEM_BUS_MENU.get(), containerId);
        this.actualSlotCount = Math.max(1, layout.actualSlotCount());
        this.gridSideLength = Math.max(1, layout.gridSideLength());
        this.visibleSideLength = Math.max(1, Math.min(MAX_VISIBLE_SIDE, this.gridSideLength));
        this.visibleSlotCount = Math.max(1, Math.min(this.actualSlotCount, this.visibleSideLength * this.visibleSideLength));
        this.busStartX = (176 - this.visibleSideLength * SLOT_SIZE) / 2 + 1;
        this.inventoryStartY = busStartY() + this.visibleSideLength * SLOT_SIZE + 16;
        checkContainerSize(container, this.visibleSlotCount);
        this.container = container;
        this.itemBus = itemBus;
        this.automation = new HatchAutomation(itemBus);
        this.addDataSlot(automation);
        container.startOpen(inventory.player);

        for (int row = 0; row < this.visibleSideLength; row++) {
            for (int column = 0; column < this.visibleSideLength; column++) {
                int slotIndex = column + row * this.visibleSideLength;
                if (slotIndex >= this.visibleSlotCount) {
                    continue;
                }
                this.addSlot(new PagedBusSlot(
                        container,
                        this,
                        slotIndex,
                        this.busStartX + column * SLOT_SIZE,
                        busStartY() + row * SLOT_SIZE
                ));
            }
        }

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                this.addSlot(new Slot(
                        inventory,
                        column + row * 9 + 9,
                        8 + column * SLOT_SIZE,
                        this.inventoryStartY + row * SLOT_SIZE
                ));
            }
        }

        for (int column = 0; column < 9; column++) {
            this.addSlot(new Slot(
                    inventory,
                    column,
                    8 + column * SLOT_SIZE,
                    this.inventoryStartY + 58
            ));
        }
    }

    @Override
    public boolean stillValid(Player player) {
        if (this.itemBus == null || this.itemBus.getLevel() == null) {
            return this.container.stillValid(player);
        }
        BlockPos pos = this.itemBus.getBlockPos();
        return this.container.stillValid(player)
                && !this.itemBus.isRemoved()
                && player.distanceToSqr(
                pos.getX() + 0.5D,
                pos.getY() + 0.5D,
                pos.getZ() + 0.5D
        ) <= 64.0D;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index >= visibleSlotCount && automation.output()) return ItemStack.EMPTY;
        ItemStack original = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot.hasItem()) {
            ItemStack stack = slot.getItem();
            original = stack.copy();
            int playerInventoryStart = this.visibleSlotCount;
            int playerInventoryEnd = playerInventoryStart + 27;
            int hotbarEnd = playerInventoryEnd + 9;

            if (index < this.visibleSlotCount) {
                if (!this.moveItemStackTo(stack, playerInventoryStart, hotbarEnd, true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!this.moveItemStackTo(stack, 0, this.visibleSlotCount, false)) {
                return ItemStack.EMPTY;
            }

            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }
        return original;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        this.container.stopOpen(player);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == HatchAutomation.BUTTON) return stillValid(player) && automation.toggle();
        if (id == BUTTON_PREVIOUS_PAGE) {
            return this.setPage(this.currentPage - 1);
        }
        if (id == BUTTON_NEXT_PAGE) {
            return this.setPage(this.currentPage + 1);
        }
        if (id == BUTTON_PREVIOUS_10_PAGES) {
            return this.setPage(this.currentPage - 10);
        }
        if (id == BUTTON_NEXT_10_PAGES) {
            return this.setPage(this.currentPage + 10);
        }
        if (id == BUTTON_PREVIOUS_100_PAGES) {
            return this.setPage(this.currentPage - 100);
        }
        if (id == BUTTON_NEXT_100_PAGES) {
            return this.setPage(this.currentPage + 100);
        }
        if (id >= BUTTON_JUMP_TO_PAGE_BASE) {
            return this.setPage(id - BUTTON_JUMP_TO_PAGE_BASE);
        }
        return false;
    }

    public int actualSlotCount() {
        return this.actualSlotCount;
    }

    public int visibleSideLength() {
        return this.visibleSideLength;
    }

    public int visibleSlotCount() {
        return this.visibleSlotCount;
    }

    public int currentPage() {
        return this.currentPage;
    }

    public int pageCount() {
        return Math.max(1, (this.actualSlotCount + this.visibleSlotCount - 1) / this.visibleSlotCount);
    }

    public int actualSlotForVisibleSlot(int visibleSlot) {
        return this.currentPage * this.visibleSlotCount + visibleSlot;
    }

    public int visibleSlotCountOnCurrentPage() {
        int remaining = this.actualSlotCount - this.currentPage * this.visibleSlotCount;
        return Math.max(0, Math.min(this.visibleSlotCount, remaining));
    }

    public boolean hasPreviousPage() {
        return this.currentPage > 0;
    }

    public boolean hasNextPage() {
        return this.currentPage + 1 < this.pageCount();
    }

    public int busStartX() {
        return this.busStartX;
    }

    public int busStartY() {
        return pageCount() > 1 ? BUS_START_Y + 22 : BUS_START_Y;
    }

    public int inventoryStartY() {
        return this.inventoryStartY;
    }

    public int imageHeight() {
        return this.inventoryStartY + 83;
    }

    private static BusLayout readLayout(@Nullable RegistryFriendlyByteBuf data) {
        if (data == null) {
            return new BusLayout(4, 2);
        }
        return new BusLayout(data.readVarInt(), data.readVarInt());
    }

    private static int visibleSlotCount(BusLayout layout) {
        int visibleSide = Math.max(1, Math.min(MAX_VISIBLE_SIDE, layout.gridSideLength()));
        return Math.max(1, Math.min(Math.max(1, layout.actualSlotCount()), visibleSide * visibleSide));
    }

    private boolean setPage(int page) {
        int clamped = Math.max(0, Math.min(page, this.pageCount() - 1));
        if (clamped == this.currentPage) {
            return false;
        }
        this.currentPage = clamped;
        this.slotsChanged(this.container);
        this.broadcastChanges();
        return true;
    }

    private record BusLayout(int actualSlotCount, int gridSideLength) {
    }

    private static final class PagedBusSlot extends Slot {
        private final ItemBusMenu menu;
        private final int visibleSlot;

        private PagedBusSlot(Container container, ItemBusMenu menu, int visibleSlot, int x, int y) {
            super(container, visibleSlot, x, y);
            this.menu = menu;
            this.visibleSlot = visibleSlot;
        }

        @Override
        public int getMaxStackSize() {
            return menu.actualSlotCount == 1 ? 1 : super.getMaxStackSize();
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            if (menu.automation.output()) return false;
            if (menu.actualSlotCount == 1 && !dev.oriontech.neoforge.api.rdu.RduCapabilities.isMedium(stack)) return false;
            return container.canPlaceItem(mappedSlot(), stack);
        }

        @Override
        public ItemStack getItem() {
            return this.container.getItem(this.mappedSlot());
        }

        @Override
        public void set(ItemStack stack) {
            this.container.setItem(this.mappedSlot(), stack);
            this.setChanged();
        }

        @Override
        public ItemStack remove(int amount) {
            return this.container.removeItem(this.mappedSlot(), amount);
        }

        @Override
        public int getSlotIndex() {
            return this.mappedSlot();
        }

        @Override
        public int getContainerSlot() {
            return this.mappedSlot();
        }

        @Override
        public boolean isActive() {
            return this.visibleSlot < this.menu.visibleSlotCountOnCurrentPage();
        }

        private int mappedSlot() {
            if (this.container instanceof ItemBusBlockEntity) {
                return this.menu.actualSlotForVisibleSlot(this.visibleSlot);
            }
            return this.visibleSlot;
        }
    }
}
