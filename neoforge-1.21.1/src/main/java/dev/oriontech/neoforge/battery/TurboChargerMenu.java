package dev.oriontech.neoforge.battery;

import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class TurboChargerMenu extends AbstractContainerMenu {
    private final Container storage;
    private final DataSlot powerLimit = DataSlot.standalone();

    public TurboChargerMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    TurboChargerMenu(int id, Inventory player, TurboChargerBlockEntity charger) {
        super(ModMenus.TURBO_CHARGER.get(), id);
        storage = charger == null ? new SimpleContainer(1) : charger.inventory();
        if (charger != null) powerLimit.set(charger.powerLimit());
        addDataSlot(powerLimit);
        addSlot(new Slot(storage, 0, 80, 24) {
            @Override public int getMaxStackSize() { return 1; }
            @Override public boolean mayPlace(ItemStack stack) { return TurboChargerBlockEntity.chargeable(stack); }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(player, 9 + row * 9 + col, 8 + 18 * col, 84 + 18 * row));
            }
        }
        for (int col = 0; col < 9; col++) addSlot(new Slot(player, col, 8 + 18 * col, 142));
    }

    public int powerLimit() { return powerLimit.get(); }
    @Override public boolean stillValid(Player player) { return storage.stillValid(player); }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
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
