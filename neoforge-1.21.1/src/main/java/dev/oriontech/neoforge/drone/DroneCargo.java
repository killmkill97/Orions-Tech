package dev.oriontech.neoforge.drone;

import dev.kmutliblock.block.entity.*;
import dev.kmutliblock.multiblock.PartRole;
import dev.oriontech.neoforge.drone.DispatchRules.Resource;
import dev.oriontech.neoforge.filter.FluidFilters;
import dev.oriontech.neoforge.filter.SlotFilters;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;

/** One manifest, owned exclusively by the sending controller until delivery. */
final class DroneCargo {
    static final class Ports {
        final List<ItemBusBlockEntity> inputs = new ArrayList<>(), outputs = new ArrayList<>();
        final List<FluidHatchBlockEntity> tanks = new ArrayList<>(), drains = new ArrayList<>();
        final List<EnergyInputHatchBlockEntity> power = new ArrayList<>();
        ConfigurationHatch.Entity config;

        void add(BlockEntity part) {
            if (part instanceof ItemBusBlockEntity bus)
                (bus.role() == PartRole.ITEM_INPUT ? inputs : outputs).add(bus);
            if (part instanceof FluidHatchBlockEntity hatch)
                (hatch.role() == PartRole.FLUID_INPUT ? tanks : drains).add(hatch);
            if (part instanceof EnergyInputHatchBlockEntity hatch) power.add(hatch);
            if (part instanceof ConfigurationHatch.Entity hatch) config = hatch;
        }

        boolean enough(int amount) {
            for (var hatch : power) {
                if (hatch.storedEnergy() >= amount) return true;
                amount -= (int) hatch.storedEnergy();
            }
            return false;
        }

        void spend(int amount) {
            for (var hatch : power) {
                int debit = (int) Math.min(amount, hatch.storedEnergy());
                hatch.consumeEnergy(debit, false);
                if ((amount -= debit) == 0) return;
            }
        }

        boolean has(DispatchRules.Rule rule) {
            var key = rule.resource();
            int left = rule.amount();
            if (key.fluid()) {
                for (var tank : tanks) {
                    var stack = tank.storedFluid();
                    if (key.matches(stack) && (left -= stack.getAmount()) <= 0) return true;
                }
            } else {
                for (var bus : inputs) for (var entry : bus.storedItems()) {
                    var stack = entry.getValue();
                    if (key.matches(stack) && (left -= stack.getCount()) <= 0) return true;
                }
            }
            return false;
        }
    }

    private final List<ItemStack> items = new ArrayList<>();
    private final List<FluidStack> fluids = new ArrayList<>();
    long itemCount, fluidCount;

    boolean empty() { return items.isEmpty() && fluids.isEmpty(); }

    boolean load(Ports ports) {
        if (!empty()) return false;
        var rules = ports.config.rules;
        boolean matched = false;
        Map<Resource,Integer> requested = null;
        for (var rule : rules.slots) {
            if (rule == null) continue;
            if (!ports.has(rule)) {
                if (rules.requireAll) return false;
                continue;
            }
            matched = true;
            if (rules.exact) {
                if (requested == null) requested = new LinkedHashMap<>();
                requested.merge(rule.resource(), rule.amount(), Math::max);
            } else if (!rules.requireAll) break;
        }
        if (!matched) return false;
        if (requested == null) {
            takeItems(ports, null, Long.MAX_VALUE);
            takeFluids(ports, null, Long.MAX_VALUE);
        } else {
            // Specific cargo also satisfies overlapping tag thresholds. Top up tags last.
            requested.forEach((key, amount) -> { if (!key.tag()) take(ports, key, amount); });
            requested.forEach((key, amount) -> { if (key.tag()) take(ports, key, amount); });
        }
        return !empty();
    }

    private void take(Ports ports, Resource key, long left) {
        if (key.fluid()) {
            for (var stack : fluids) if (key.matches(stack)) left -= stack.getAmount();
            if (left > 0) takeFluids(ports, key, left);
        } else {
            for (var stack : items) if (key.matches(stack)) left -= stack.getCount();
            if (left > 0) takeItems(ports, key, left);
        }
    }

    private void takeItems(Ports ports, Resource key, long left) {
        for (var bus : ports.inputs) for (int i = 0; i < bus.getContainerSize(); i++) {
            var stack = bus.getItem(i);
            if (stack.isEmpty() || key != null && !key.matches(stack)) continue;
            var removed = bus.removeItem(i, (int)Math.min(left, stack.getCount()));
            if (removed.isEmpty()) continue;
            items.add(removed);
            itemCount += removed.getCount();
            if ((left -= removed.getCount()) == 0) return;
        }
    }

    private void takeFluids(Ports ports, Resource key, long left) {
        for (var tank : ports.tanks) {
            var fluid = tank.storedFluid();
            if (fluid.isEmpty() || key != null && !key.matches(fluid)) continue;
            int take = (int)Math.min(left, fluid.getAmount());
            if (!tank.drainFluid(fluid.getFluid(), take, true)) continue;
            fluids.add(fluid.copyWithAmount(take));
            fluidCount += take;
            if ((left -= take) == 0) return;
        }
    }

    void unload(Ports ports) {
        for (var stack : items) {
            for (var bus : ports.outputs) {
                for (int i = 0; i < bus.getContainerSize() && !stack.isEmpty(); i++) {
                    if (!SlotFilters.allows((BlockEntity)bus, i, stack)) continue;
                    int moved = bus.insertIntoSlot(i, stack, stack.getCount());
                    stack.shrink(moved);
                    itemCount -= moved;
                }
                if (stack.isEmpty()) break;
            }
        }
        items.removeIf(ItemStack::isEmpty);
        for (var fluid : fluids) {
            for (var hatch : ports.drains) {
                var stored = hatch.storedFluid();
                if (!stored.isEmpty() && !FluidStack.isSameFluidSameComponents(stored, fluid)) continue;
                if (!FluidFilters.allows(hatch, 0, fluid)) continue;
                int moved = hatch.fillFluid(fluid, true);
                fluid.shrink(moved);
                fluidCount -= moved;
                if (fluid.isEmpty()) break;
            }
        }
        fluids.removeIf(FluidStack::isEmpty);
    }

    void save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag stacks = new ListTag(), tanks = new ListTag();
        for (var item : items) {
            var entry = new CompoundTag();
            entry.put("Stack", item.copyWithCount(1).save(provider));
            entry.putInt("Size", item.getCount());
            stacks.add(entry);
        }
        for (var fluid : fluids) tanks.add(fluid.save(provider));
        tag.put("Items", stacks);
        tag.put("Fluids", tanks);
    }

    static DroneCargo read(CompoundTag tag, HolderLookup.Provider provider) {
        var cargo = new DroneCargo();
        for (var raw : tag.getList("Items", Tag.TAG_COMPOUND)) {
            var entry = (CompoundTag)raw;
            var stack = ItemStack.parseOptional(provider, entry.getCompound("Stack")).copyWithCount(entry.getInt("Size"));
            if (!stack.isEmpty()) {
                cargo.items.add(stack);
                cargo.itemCount += stack.getCount();
            }
        }
        for (var raw : tag.getList("Fluids", Tag.TAG_COMPOUND)) {
            var fluid = FluidStack.parseOptional(provider, (CompoundTag)raw);
            if (!fluid.isEmpty()) {
                cargo.fluids.add(fluid);
                cargo.fluidCount += fluid.getAmount();
            }
        }
        return cargo;
    }
}
