package dev.spacedcore.rocket;

import dev.spacedcore.item.RocketLinkerItem;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** All server menus address the same physical linker slot, including simultaneous viewers. */
final class RocketLinkerContainer implements Container {
    private final RocketEntity rocket;

    RocketLinkerContainer(RocketEntity rocket) {
        this.rocket = rocket;
    }

    @Override public int getContainerSize() { return 1; }
    @Override public int getMaxStackSize() { return 1; }
    @Override public boolean isEmpty() { return rocket.linkerSlot().isEmpty(); }
    @Override public ItemStack getItem(int slot) { return slot == 0 ? rocket.linkerSlot() : ItemStack.EMPTY; }
    @Override public boolean stillValid(Player player) { return rocket.accessible(player); }
    @Override public void setChanged() {}

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot == 0 && !rocket.cargoLocked() && stack.getItem() instanceof RocketLinkerItem;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (slot == 0 && !rocket.cargoLocked()) rocket.setLinker(stack);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (slot != 0 || amount <= 0 || rocket.cargoLocked()) return ItemStack.EMPTY;
        ItemStack removed = rocket.linkerSlot();
        rocket.setLinker(ItemStack.EMPTY);
        return removed;
    }

    @Override public ItemStack removeItemNoUpdate(int slot) { return removeItem(slot, 1); }
    @Override public void clearContent() { setItem(0, ItemStack.EMPTY); }
}
