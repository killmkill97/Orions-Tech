package dev.oriontech.neoforge.filter;

import dev.kmutliblock.block.entity.FluidHatchBlockEntity;
import dev.kmutliblock.block.entity.ItemBusBlockEntity;
import dev.oriontech.neoforge.boiler.BoilerBlockEntity;
import dev.oriontech.neoforge.generator.GeneratorBlockEntity;
import dev.oriontech.neoforge.machine.SingleMachineBlockEntity;
import dev.oriontech.neoforge.pump.Pump;
import dev.oriontech.neoforge.superstorage.SuperChestBlockEntity;
import dev.oriontech.neoforge.superstorage.SuperTankBlockEntity;
import dev.oriontech.neoforge.tank.FluidTankBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.HashSet;

/** Same-type machines have matching slot indices across tiers. Bus capacities can differ. */
public final class ClipboardFilters {
    private ClipboardFilters() {}

    private static int itemCount(BlockEntity be) {
        if (be instanceof SuperChestBlockEntity) return 1;
        if (be instanceof SingleMachineBlockEntity || be instanceof BoilerBlockEntity || be instanceof ItemBusBlockEntity)
            return ((Container)be).getContainerSize();
        return 0;
    }

    private static int fluidCount(BlockEntity be) {
        if (be instanceof SingleMachineBlockEntity machine) return machine.fluids().getTanks();
        if (be instanceof BoilerBlockEntity) return 2;
        if (be instanceof FluidHatchBlockEntity || be instanceof GeneratorBlockEntity || be instanceof Pump.Entity
                || be instanceof SuperTankBlockEntity || be instanceof FluidTankBlockEntity tank && !tank.creative()) return 1;
        return 0;
    }

    private static FluidStack contents(BlockEntity be, int slot) {
        if (be instanceof SingleMachineBlockEntity machine) return machine.fluids().getFluidInTank(slot);
        if (be instanceof BoilerBlockEntity boiler) return boiler.handler().getFluidInTank(slot);
        if (be instanceof FluidHatchBlockEntity hatch) return hatch.storedFluid();
        if (be instanceof GeneratorBlockEntity generator) return generator.fuel().getFluid();
        if (be instanceof Pump.Entity pump) return pump.fluid();
        if (be instanceof SuperTankBlockEntity tank) return tank.storedFluid();
        if (be instanceof FluidTankBlockEntity tank) return tank.storedFluid();
        return FluidStack.EMPTY;
    }

    private static int index(String key) {
        try { return Integer.parseInt(key); }
        catch (NumberFormatException invalid) { return -1; }
    }

    public static void copy(BlockEntity be, CompoundTag data) {
        var lookup = be.getLevel().registryAccess();
        int items = itemCount(be), fluids = fluidCount(be);
        if (items > 0) {
            var saved = new CompoundTag();
            saved.putInt("size", items);
            for (String key : SlotFilters.configuredSlots(be)) {
                int slot = index(key);
                if (slot >= 0 && slot < items) saved.put(key, SlotFilters.get(be, slot).save(lookup));
            }
            data.put("items", saved);
        }
        if (fluids > 0) {
            var saved = new CompoundTag();
            for (int slot = 0; slot < fluids; slot++)
                saved.put(Integer.toString(slot), FluidFilters.get(be, slot).save(lookup));
            data.put("fluids", saved);
        }
    }

    public static int paste(BlockEntity be, CompoundTag data) {
        var lookup = be.getLevel().registryAccess();
        int conflicts = 0;
        var items = data.getCompound("items");
        if (be instanceof SingleMachineBlockEntity machine
                && machine.kind() == dev.oriontech.neoforge.machine.MachineKind.CHEMICAL_REACTOR
                && items.getInt("size") == 5) {
            items = items.copy();
            SlotFilters.expandReactorInputs(items);
            items.putInt("size", machine.getContainerSize());
        }
        int count = Math.min(itemCount(be), items.getInt("size"));
        if (count > 0) {
            // Clear old filters inside the shared range without scanning empty virtual bus slots.
            var keys = new HashSet<>(SlotFilters.configuredSlots(be));
            keys.addAll(items.getAllKeys());
            for (String key : keys) {
                if (key.equals("size")) continue;
                int slot = index(key);
                if (slot < 0 || slot >= count) continue;
                var filter = SlotRule.load(items.getCompound(key), lookup);
                var held = be instanceof SuperChestBlockEntity chest ? chest.storedItem() : ((Container)be).getItem(slot);
                if ((filter.mode() == 2 && filter.exemplar().isEmpty()) || (!held.isEmpty() && !filter.allows(held))) {
                    conflicts++;
                    continue;
                }
                SlotFilters.set(be, slot, filter);
            }
        }
        var fluids = data.getCompound("fluids");
        if (be instanceof SingleMachineBlockEntity machine
                && machine.kind() == dev.oriontech.neoforge.machine.MachineKind.MIXER
                && fluids.contains("4")) {
            fluids = fluids.copy();
            FluidFilters.restoreMixerLayout(fluids);
        }
        for (int slot = 0; slot < fluidCount(be); slot++) {
            String key = Integer.toString(slot);
            if (!fluids.contains(key)) continue;
            var filter = FluidSlotRule.load(fluids.getCompound(key), lookup);
            var held = contents(be, slot);
            if ((filter.mode() == 2 && filter.exemplar().isEmpty()) || (!held.isEmpty() && !filter.allows(held))) {
                conflicts++;
                continue;
            }
            FluidFilters.set(be, slot, filter);
        }
        return conflicts;
    }
}
