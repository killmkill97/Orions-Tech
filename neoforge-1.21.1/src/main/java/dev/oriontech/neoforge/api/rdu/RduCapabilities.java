package dev.oriontech.neoforge.api.rdu;

import dev.spacedcore.block.entity.ItemBusBlockEntity;
import dev.spacedcore.item.AstronomicalDataStickItem;
import dev.spacedcore.registry.NFContent;
import java.util.Optional;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

public final class RduCapabilities {
    private static final ResourceLocation ID = ResourceLocation.parse("orionstech:rdu_storage");
    public static final ItemCapability<RduStorage, Void> ITEM = ItemCapability.createVoid(ID, RduStorage.class);
    public static final BlockCapability<RduStorage, Direction> BLOCK = BlockCapability.createSided(ID, RduStorage.class);

    private RduCapabilities() {}

    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(BLOCK, dev.oriontech.neoforge.registry.ModDataBank.PORT.get(), (port, side) -> port);
        event.registerItem(ITEM, (stack, unused) -> new AstronomicalDataStickItem.Storage(stack),
                NFContent.ASTRONOMICAL_DATA_STICK.get());
        event.registerBlockEntity(BLOCK, NFContent.ITEM_BUS_BLOCK_ENTITY.get(),
                (bus, side) -> bus.isDataHatch() ? new Hatch(bus) : null);
    }

    public static boolean isMedium(ItemStack stack) {
        return !stack.isEmpty() && stack.getCapability(ITEM) != null;
    }

    /** Resolve the live slot on each operation, even when another mod caches this capability. */
    public record Hatch(ItemBusBlockEntity bus) implements RduStorage {
        private RduStorage medium() {
            if (bus.isRemoved() || !bus.isDataHatch()) return null;
            var stack = bus.getItem(0);
            return stack.isEmpty() ? null : stack.getCapability(ITEM);
        }

        @Override public Optional<RduStack> contents() {
            var storage = medium();
            return storage == null ? Optional.empty() : storage.contents();
        }

        @Override public long capacity() {
            var storage = medium();
            return storage == null ? 0 : storage.capacity();
        }

        @Override public long insert(RduStack offered, boolean simulate) {
            var storage = medium();
            long moved = storage == null ? 0 : storage.insert(offered, simulate);
            if (!simulate && moved > 0) bus.setChanged();
            return moved;
        }

        @Override public long extract(RduStack requested, boolean simulate) {
            var storage = medium();
            long moved = storage == null ? 0 : storage.extract(requested, simulate);
            if (!simulate && moved > 0) bus.setChanged();
            return moved;
        }
    }
}
