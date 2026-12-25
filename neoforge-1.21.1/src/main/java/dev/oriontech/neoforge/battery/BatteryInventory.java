package dev.oriontech.neoforge.battery;

import dev.oriontech.neoforge.deprogrammer.CuriosDeprogrammerCompat;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** A single ordering for discharge, individual bindings and the all-batteries toggle. */
record BatteryInventory(Inventory inventory, List<ItemStack> equipped) {
    BatteryInventory(Player player) {
        this(player.getInventory(), CuriosDeprogrammerCompat.equippedItems(player));
    }

    int size() {
        return inventory.getContainerSize() + equipped.size();
    }

    ItemStack get(int slot) {
        int vanilla = inventory.getContainerSize();
        return slot < vanilla ? inventory.getItem(slot) : equipped.get(slot - vanilla);
    }
}
