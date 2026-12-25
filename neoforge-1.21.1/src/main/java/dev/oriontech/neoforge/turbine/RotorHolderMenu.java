package dev.oriontech.neoforge.turbine;

import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class RotorHolderMenu extends AbstractContainerMenu {
    private final Container storage;
    private final net.minecraft.world.inventory.DataSlot locked = net.minecraft.world.inventory.DataSlot.standalone();
    private final RotorHolderBlock.Entity holder;
    public boolean locked() { return holder == null ? locked.get() != 0 : holder.rpm() > 0; }
    @Override public void broadcastChanges() {
        if (holder != null) locked.set(holder.rpm() > 0 ? 1 : 0);
        super.broadcastChanges();
    }

    public RotorHolderMenu(int id, Inventory player) {
        this(id, player, new SimpleContainer(1), null);
    }

    RotorHolderMenu(int id, Inventory player, Container storage, RotorHolderBlock.Entity holder) {
        super(ModMenus.ROTOR_HOLDER.get(), id);
        this.storage = storage;
        this.holder = holder;
        if (holder != null) locked.set(holder.rpm() > 0 ? 1 : 0);
        addDataSlot(locked);
        addSlot(new Slot(storage, 0, 80, 27) {
            @Override public int getMaxStackSize() { return 1; }
            @Override public boolean mayPlace(ItemStack stack) { return !locked() && LargeRotorItem.remainingSeconds(stack) > 0; }
            @Override public boolean mayPickup(Player player) { return !locked(); }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(player, 9 + row * 9 + col, 8 + 18 * col, 84 + 18 * row));
            }
        }
        for (int col = 0; col < 9; col++) addSlot(new Slot(player, col, 8 + 18 * col, 142));
    }

    @Override public boolean stillValid(Player player) { return storage.stillValid(player); }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (locked() || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        if (!(index == 0 ? moveItemStackTo(stack, 1, slots.size(), true) : moveItemStackTo(stack, 0, 1, false))) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return before;
    }
}
