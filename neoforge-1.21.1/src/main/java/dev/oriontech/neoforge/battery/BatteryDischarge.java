package dev.oriontech.neoforge.battery;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

import java.util.ArrayList;
import java.util.Comparator;

final class BatteryDischarge {
    private record Target(IEnergyStorage storage, int demand) {}
    private static final Comparator<Target> BY_DEMAND = Comparator.comparingInt(Target::demand);

    private BatteryDischarge() {}

    static void tick(Inventory inventory, int slot, ItemStack battery) {
        // NeoForge gives inventoryTick a global slot index, including armor and the offhand.
        int size = inventory.getContainerSize();
        if (slot < 0 || slot >= size || inventory.getItem(slot) != battery) return;
        for (int i = 0; i < slot; i++) {
            if (EnergyBatteryItem.enabled(inventory.getItem(i))) return;
        }

        // Only the first enabled battery runs the shared pass, even if it was emptied this tick.
        long available = 0;
        for (int i = slot; i < size; i++) {
            ItemStack source = inventory.getItem(i);
            if (source.getCount() == 1 && EnergyBatteryItem.enabled(source)) {
                available += Math.min(Integer.MAX_VALUE, EnergyBatteryItem.stored(source));
            }
        }
        if (available == 0) return;

        ArrayList<Target> targets = null;
        int offer = (int) Math.min(available, Integer.MAX_VALUE);
        for (int i = 0; i < size; i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty() || stack.getItem() instanceof EnergyBatteryItem) continue;
            IEnergyStorage storage = stack.getCapability(Capabilities.EnergyStorage.ITEM);
            if (storage == null || !storage.canReceive()) continue;
            int demand = Math.min(offer, storage.receiveEnergy(offer, true));
            if (demand <= 0) continue;
            if (targets == null) targets = new ArrayList<>();
            targets.add(new Target(storage, demand));
        }
        if (targets == null) return;

        // Fill smaller requests first, then share the remainder evenly without calling an item twice.
        targets.sort(BY_DEMAND);
        long remaining = available;
        for (int i = 0; i < targets.size() && remaining > 0; i++) {
            Target target = targets.get(i);
            int share = (int) Math.min(target.demand(), Math.ceilDiv(remaining, targets.size() - i));
            remaining -= Math.clamp(target.storage().receiveEnergy(share, false), 0, share);
        }

        long transferred = available - remaining;
        if (transferred == 0) return;
        for (int i = slot; i < size && transferred > 0; i++) {
            ItemStack source = inventory.getItem(i);
            if (source.getCount() != 1 || !EnergyBatteryItem.enabled(source)) continue;
            IEnergyStorage storage = source.getCapability(Capabilities.EnergyStorage.ITEM);
            transferred -= storage.extractEnergy((int) Math.min(transferred, Integer.MAX_VALUE), false);
        }
        inventory.setChanged();
    }
}
