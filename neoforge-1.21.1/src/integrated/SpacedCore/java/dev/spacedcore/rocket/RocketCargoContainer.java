package dev.spacedcore.rocket;

import java.util.function.BooleanSupplier;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/** Adapts a rocket's persisted cargo slots to vanilla menu slots. */
public final class RocketCargoContainer implements Container {
    private final RocketEntity rocket;
    private final BooleanSupplier allowInsert;
    private final BooleanSupplier allowExtract;

    public RocketCargoContainer(RocketEntity rocket, boolean allowInsert, boolean allowExtract) {
        this(rocket, () -> allowInsert, () -> allowExtract);
    }

    public RocketCargoContainer(
            RocketEntity rocket,
            BooleanSupplier allowInsert,
            BooleanSupplier allowExtract
    ) {
        this.rocket = rocket;
        this.allowInsert = allowInsert;
        this.allowExtract = allowExtract;
    }

    private IItemHandler extractHandler() {
        return rocket.cargoItemHandler(false);
    }

    boolean mayTake(int slot) {
        ItemStack existing = getItem(slot);
        return allowExtract.getAsBoolean() && !rocket.cargoLocked()
                && !existing.isEmpty() && rocket.freight.mayUnload(existing, null);
    }

    // Vanilla merges stacks in place, including during shift-click. Limit the final
    // count before it splits the cursor stack, charging only for newly added items.
    int placementLimit(int slot, ItemStack stack) {
        if (slot < 0 || slot >= getContainerSize() || stack.isEmpty()) return 0;
        ItemStack existing = getItem(slot);
        boolean merge = ItemStack.isSameItemSameComponents(existing, stack);
        int current = merge ? existing.getCount() : 0;
        if (!allowInsert.getAsBoolean() || rocket.cargoLocked()) return current;
        if (!merge && !existing.isEmpty() && !mayTake(slot)) return 0;
        int space = Math.min(getMaxStackSize(), stack.getMaxStackSize()) - current;
        return space <= 0 ? current : current + (int) rocket.freight.allow(stack, null, space);
    }

    @Override
    public int getContainerSize() {
        return rocket.cargoSlotCount();
    }

    @Override
    public boolean isEmpty() {
        for (int slot = 0; slot < getContainerSize(); slot++) {
            if (!getItem(slot).isEmpty()) return false;
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        return slot >= 0 && slot < getContainerSize()
                ? rocket.cargoItem(slot)
                : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (!allowExtract.getAsBoolean() || amount <= 0) return ItemStack.EMPTY;
        return extractHandler().extractItem(slot, amount, false);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        if (!allowExtract.getAsBoolean()) return ItemStack.EMPTY;
        return extractHandler().extractItem(slot, Integer.MAX_VALUE, false);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (slot < 0 || slot >= getContainerSize()) return;
        // This is an absolute slot replacement, not an extraction followed by a new load.
        ItemStack existing = getItem(slot);
        if (!existing.isEmpty() && (stack.getCount() < existing.getCount()
                || !ItemStack.isSameItemSameComponents(existing, stack)) && !mayTake(slot)) return;
        if (!stack.isEmpty() && stack.getCount() > placementLimit(slot, stack)) return;
        rocket.setCargoItem(slot, stack);
        rocket.freight.activity();
    }

    @Override
    public boolean stillValid(Player player) {
        return rocket.accessible(player);
    }

    @Override
    public void clearContent() {
        if (allowExtract.getAsBoolean()) {
            for (int slot = 0; slot < getContainerSize(); slot++) {
                removeItemNoUpdate(slot);
            }
        }
    }

    @Override
    public void setChanged() {
        rocket.markCargoChanged();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        ItemStack existing = getItem(slot);
        int current = ItemStack.isSameItemSameComponents(existing, stack) ? existing.getCount() : 0;
        return placementLimit(slot, stack) > current;
    }
}
