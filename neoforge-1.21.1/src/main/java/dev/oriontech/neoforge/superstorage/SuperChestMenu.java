package dev.oriontech.neoforge.superstorage;

import dev.oriontech.neoforge.filter.FilterInventory;
import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

public final class SuperChestMenu extends AbstractContainerMenu {
    private final BlockPos pos;
    private final SuperChestBlockEntity chest;

    public SuperChestMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, inventory, buffer.readBlockPos());
    }

    public SuperChestMenu(int id, Inventory inventory, BlockPos pos) {
        super(ModMenus.SUPER_CHEST.get(), id);
        this.pos = pos;
        this.chest = inventory.player.level().getBlockEntity(pos) instanceof SuperChestBlockEntity be ? be : null;
        // Content packets must write into a client-local display slot, never the block capability.
        addSlot(inventory.player.level().isClientSide || chest == null
                ? new Slot(new SimpleContainer(1), 0, 80, 35) : new StorageSlot());
        for (int row = 0; row < 3; row++) for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, 9 + row * 9 + column, 8 + column * 18, 95 + row * 18));
        }
        for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, 8 + column * 18, 153));
    }

    public int storedCount() { return chest == null ? 0 : chest.storedCount(); }
    public int capacity() { return chest == null ? 0 : chest.capacity(); }
    public ItemStack storedItem() { return chest == null ? ItemStack.EMPTY : chest.storedItem(); }
    public boolean voidMode() { return chest != null && chest.voidMode(); }

    @Override public boolean clickMenuButton(Player player, int id) {
        if (id != 0 || !stillValid(player)) return false;
        if (player.level().isClientSide) return true;
        if (chest == null) return false;
        chest.setVoidMode(!chest.voidMode());
        broadcastChanges();
        return true;
    }

    @Override public boolean stillValid(Player player) {
        return player.level().getBlockState(pos).getBlock() instanceof SuperChestBlock
                && (player.level().isClientSide || chest != null && !chest.isRemoved() && player.level().getBlockEntity(pos) == chest)
                && player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) < 64;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (player.level().isClientSide || !stillValid(player) || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack moving = slot.getItem().copy();
        ItemStack original = moving.copy();
        if (index == 0) {
            if (!moveItemStackTo(moving, 1, slots.size(), true)) return ItemStack.EMPTY;
            chest.extractAmount(original, original.getCount() - moving.getCount(), false);
        } else {
            long inserted = chest.insertAmount(moving, moving.getCount(), false);
            if (inserted <= 0) return ItemStack.EMPTY;
            moving.shrink((int)inserted);
            slot.setByPlayer(moving);
        }
        return original;
    }

    @Override public void clicked(int slot, int button, ClickType type, Player player) {
        // Vanilla repeats quickMoveStack while the source keeps the same item type.
        // A bulk source therefore needs to handle one shift-click explicitly, once.
        if (slot == 0 && type == ClickType.QUICK_MOVE) {
            quickMoveStack(player, 0); return;
        }
        if (slot != 0 || type != ClickType.PICKUP && type != ClickType.SWAP) {
            super.clicked(slot, button, type, player); return;
        }
        if (player.level().isClientSide || !stillValid(player)) return;
        if (type == ClickType.SWAP) {
            if (button < 0 || button > 8 && button != 40) return;
            ItemStack hotbar = player.getInventory().getItem(button);
            ItemStack key = chest.storedItem();
            // A hotbar swap extracts the old contents first. Reject a blocked replacement before either side changes.
            if (!hotbar.isEmpty() && !chest.matchesFilter(hotbar)) return;
            if (hotbar.isEmpty()) {
                int taken = (int)chest.extractAmount(key, key.getMaxStackSize(), false);
                if (taken > 0) player.getInventory().setItem(button, key.copyWithCount(taken));
            } else if (key.isEmpty() || ItemStack.isSameItemSameComponents(key, hotbar)) {
                int inserted = (int)chest.insertAmount(hotbar, hotbar.getCount(), false);
                var rest = hotbar.copy(); rest.shrink(inserted); player.getInventory().setItem(button, rest);
            } else if (chest.storedCount() <= key.getMaxStackSize() && hotbar.getCount() <= chest.capacity()) {
                int count = chest.storedCount();
                chest.extractAmount(key, count, false); chest.insertAmount(hotbar, hotbar.getCount(), false);
                player.getInventory().setItem(button, key.copyWithCount(count));
            }
            return;
        }
        if (button != 0 && button != 1) return;
        ItemStack carried = getCarried();
        if (!carried.isEmpty()) {
            int inserted = (int)chest.insertAmount(carried, button == 1 ? 1 : carried.getCount(), false);
            var rest = carried.copy(); rest.shrink(inserted); setCarried(rest);
        } else {
            ItemStack key = chest.storedItem();
            int visible = Math.min(chest.storedCount(), key.getMaxStackSize());
            int taken = (int)chest.extractAmount(key, button == 1 ? (visible + 1) / 2 : visible, false);
            if (taken > 0) setCarried(key.copyWithCount(taken));
        }
    }

    /** Bind the server display slot to the chest without exposing the bulk count as a vanilla stack. */
    private final class StorageDisplay extends SimpleContainer implements FilterInventory {
        StorageDisplay() { super(1); }
        @Override public SuperChestBlockEntity filterOwner() { return chest; }
    }

    /** Standard slot interactions operate on a bounded display; only deltas touch the bulk store. */
    private final class StorageSlot extends Slot {
        StorageSlot() { super(new StorageDisplay(), 0, 80, 35); }
        @Override public ItemStack getItem() { return chest.handler().extractItem(0, Integer.MAX_VALUE, true); }
        @Override public boolean mayPlace(ItemStack stack) { return chest.handler().isItemValid(0, stack); }
        @Override public int getMaxStackSize() { return 64; }
        @Override public int getMaxStackSize(ItemStack stack) {
            return (int)Math.min(stack.getMaxStackSize(), (long)getItem().getCount() + chest.capacity() - chest.storedCount());
        }
        @Override public ItemStack remove(int count) { return chest.handler().extractItem(0, count, false); }
        @Override public void set(ItemStack stack) {
            ItemStack old = getItem();
            if (stack.isEmpty()) { chest.extractAmount(old, old.getCount(), false); return; }
            if (!old.isEmpty() && !ItemStack.isSameItemSameComponents(old, stack)) return;
            int delta = stack.getCount() - old.getCount();
            if (delta > 0) chest.insertAmount(stack, delta, false);
            else if (delta < 0) chest.extractAmount(old, -(long)delta, false);
        }
        @Override public void setChanged() { chest.setChanged(); }
    }
}
