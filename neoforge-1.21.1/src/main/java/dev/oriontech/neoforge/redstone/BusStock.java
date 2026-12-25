package dev.oriontech.neoforge.redstone;

import dev.kmutliblock.block.entity.ItemBusBlockEntity;
import dev.kmutliblock.multiblock.PartRole;
import dev.oriontech.neoforge.me.MeBuffer;
import dev.oriontech.neoforge.me.MeDeviceEntity;
import dev.oriontech.neoforge.me.MeHatches;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Shared by the control hatches of one structure. Inputs precede outputs in structure order. */
final class BusStock {
    static final BusStock EMPTY = new BusStock();
    private record Bus(BlockEntity entity, int size) {}
    private final List<Bus> buses = new ArrayList<>();
    private int inputs;
    private long inputSlots, slots;

    void add(BlockEntity part) {
        boolean input;
        int size;
        if (part instanceof ItemBusBlockEntity bus) {
            input = bus.role() == PartRole.ITEM_INPUT;
            size = bus.getContainerSize();
        } else if (part instanceof MeDeviceEntity me &&
                (me.kind() == MeHatches.Kind.ITEM_INPUT || me.kind() == MeHatches.Kind.ITEM_OUTPUT)) {
            input = me.kind() == MeHatches.Kind.ITEM_INPUT;
            size = MeBuffer.TYPES;
        } else return;
        if (input) {
            buses.add(inputs++, new Bus(part, size));
            inputSlots += size;
        } else buses.add(new Bus(part, size));
        slots += size;
    }

    int size() { return (int)Math.min(slots, Integer.MAX_VALUE); }
    int inputs() { return (int)Math.min(inputSlots, Integer.MAX_VALUE); }

    // A missing inventory must not satisfy an "empty" rule.
    long count(StockRules.Rule rule) {
        int slot = rule.slot();
        if (buses.isEmpty() || rule.fluid() || slot >= size()) return -1;
        var filter = rule.id() == null ? null : BuiltInRegistries.ITEM.get(rule.id());
        long total = 0;
        for (int i = 0; i < buses.size(); i++) {
            var bus = buses.get(i);
            if (slot >= bus.size) {
                slot -= bus.size;
                continue;
            }
            var entity = bus.entity;
            if (entity.isRemoved() || entity.getLevel() == null || !entity.getLevel().hasChunkAt(entity.getBlockPos())) return -1;
            if (entity instanceof ItemBusBlockEntity inventory) {
                if (slot >= 0) {
                    var item = inventory.getItem(slot);
                    return filter == null || item.is(filter) ? item.getCount() : 0;
                }
                // Sparse buses can have many empty virtual slots.
                for (var entry : inventory.storedItems()) {
                    var item = entry.getValue();
                    if (filter == null || item.is(filter)) total += item.getCount();
                }
            } else if (entity instanceof MeDeviceEntity me) {
                var data = me.data();
                if (data == null) return -1;
                for (int j = Math.max(0, slot); j < (slot < 0 ? bus.size : slot + 1); j++) {
                    if (data.main.unresolved(j)) return -1;
                    var key = data.main.key(j);
                    if (key != null && (filter == null || key.isItem(filter))) total += data.main.amount(j);
                }
                if (slot >= 0) return total;
            }
        }
        return total;
    }
}
