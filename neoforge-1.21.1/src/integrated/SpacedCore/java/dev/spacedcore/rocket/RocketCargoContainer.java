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

    private IItemHandler insertHandler() {
        return rocket.cargoItemHandler(allowInsert.getAsBoolean());
    }

    private IItemHandler extractHandler() {
        return rocket.cargoItemHandler(!allowExtract.getAsBoolean());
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
        if (allowExtract.getAsBoolean()) {
            extractHandler().extractItem(slot, Integer.MAX_VALUE, false);
        }
        if (allowInsert.getAsBoolean() && !stack.isEmpty()) {
            insertHandler().insertItem(slot, stack.copy(), false);
        }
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
        return allowInsert.getAsBoolean()
                && slot >= 0
                && slot < getContainerSize()
                && !stack.isEmpty();
    }
}
