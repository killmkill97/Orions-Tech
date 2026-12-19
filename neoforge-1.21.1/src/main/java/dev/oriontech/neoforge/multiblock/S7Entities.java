package dev.oriontech.neoforge.multiblock;

import dev.kmutliblock.block.entity.ItemBusBlockEntity;
import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.registry.ApiContent;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

public final class S7Entities {
    private S7Entities() {}

    public static boolean isStandardBus(ItemBusBlockEntity bus) {
        var buses = bus.role() == PartRole.ITEM_INPUT ? ApiContent.ITEM_INPUT_BUSES : ApiContent.ITEM_OUTPUT_BUSES;
        var expected = buses.get(bus.tier());
        return expected != null && bus.getBlockState().is(expected.get());
    }

    /** The validator supplies parts in local layer, row and column order for every facing. */
    public static boolean replenish(ServerLevel level, List<BlockPos> parts) {
        ItemStack source = ItemStack.EMPTY;
        boolean foundSource = false;
        for (var pos : parts) {
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof dev.oriontech.neoforge.redstone.ControlHatch.Entity) continue;
            if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof ItemBusBlockEntity bus)
                    || !isStandardBus(bus)) return false;
            if (!foundSource && bus.role() == PartRole.ITEM_INPUT) {
                source = bus.getItem(0);
                if (source.isEmpty()) return false;
                foundSource = true;
            }
        }
        if (!foundSource) return false;

        boolean filled = false;
        for (var pos : parts) {
            if (!(level.getBlockEntity(pos) instanceof ItemBusBlockEntity bus) || bus.role() != PartRole.ITEM_OUTPUT) continue;
            int limit = Math.min(source.getMaxStackSize(), bus.getMaxStackSize());
            for (int slot = 0; slot < bus.getContainerSize(); slot++) {
                var stack = bus.getItem(slot);
                if (!stack.isEmpty() && (stack.getCount() >= limit || !ItemStack.isSameItemSameComponents(stack, source))) continue;
                if (!bus.canPlaceItem(slot, source)) continue;
                bus.setItem(slot, source.copyWithCount(limit));
                filled = true;
            }
        }
        return filled;
    }
}
