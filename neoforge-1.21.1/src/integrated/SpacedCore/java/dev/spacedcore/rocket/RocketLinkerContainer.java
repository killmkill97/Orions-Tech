package dev.spacedcore.rocket;

import dev.spacedcore.item.RocketLinkerItem;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

/** The one linker slot shown by the rocket controller menu. */
public final class RocketLinkerContainer extends SimpleContainer {
    private final RocketEntity rocket;
    private boolean initializing;

    public RocketLinkerContainer(RocketEntity rocket, ItemStack initial) {
        super(1);
        this.rocket = rocket;
        initializing = true;
        super.setItem(0, initial.isEmpty() ? ItemStack.EMPTY : initial.copyWithCount(1));
        initializing = false;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot == 0 && stack.getItem() instanceof RocketLinkerItem;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        super.setItem(slot, stack);
        if (!initializing && slot == 0) rocket.setLinker(getItem(0));
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack removed = super.removeItem(slot, amount);
        if (slot == 0 && !initializing) rocket.setLinker(getItem(0));
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        ItemStack removed = super.removeItemNoUpdate(slot);
        if (slot == 0 && !initializing) rocket.setLinker(getItem(0));
        return removed;
    }

    @Override
    public void clearContent() {
        super.clearContent();
        if (!initializing) rocket.setLinker(ItemStack.EMPTY);
    }
}
