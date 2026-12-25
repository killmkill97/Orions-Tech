package dev.oriontech.neoforge.battery;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

import java.util.ArrayList;
import java.util.Comparator;

final class BatteryDischarge {
    private record Target(IEnergyStorage storage, int demand) {}
    private static final Comparator<Target> BY_DEMAND = Comparator.comparingInt(Target::demand);

    private BatteryDischarge() {}

    static void tick(ServerPlayer player, ItemStack battery) {
        // Curios calls inventoryTick with slot -1. Identify the first enabled source by stack identity
        // so both inventories share one pass, even if the first battery was emptied this tick.
        var inventory = new BatteryInventory(player);
        int size = inventory.size();
        int first = -1;
        long available = 0;
        for (int i = 0; i < size; i++) {
            ItemStack source = inventory.get(i);
            if (source.getCount() == 1 && EnergyBatteryItem.enabled(source)) {
                if (first < 0) {
                    if (source != battery) return;
                    first = i;
                }
                available += Math.min(Integer.MAX_VALUE, EnergyBatteryItem.stored(source));
            }
        }
        if (available == 0) return;

        ArrayList<Target> targets = null;
        int offer = (int) Math.min(available, Integer.MAX_VALUE);
        for (int i = 0; i < size; i++) {
            ItemStack stack = inventory.get(i);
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
        for (int i = first; i < size && transferred > 0; i++) {
            ItemStack source = inventory.get(i);
            if (source.getCount() != 1 || !EnergyBatteryItem.enabled(source)) continue;
            IEnergyStorage storage = source.getCapability(Capabilities.EnergyStorage.ITEM);
            transferred -= storage.extractEnergy((int) Math.min(transferred, Integer.MAX_VALUE), false);
        }
        player.getInventory().setChanged();
    }
}
