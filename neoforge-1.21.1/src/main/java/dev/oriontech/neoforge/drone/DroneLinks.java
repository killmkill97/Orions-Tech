package dev.oriontech.neoforge.drone;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.saveddata.SavedData;

public final class DroneLinks {
    private static final String KEY = "orionstech:drone_origin";

    /** Notify the surviving endpoint of demolition even when it was unloaded at the time. */
    static final class Broken extends SavedData {
        private final Set<UUID> ids = new HashSet<>();
        private static final Factory<Broken> FACTORY = new Factory<>(Broken::new, (tag, registries) -> {
            var data = new Broken();
            for (var key : tag.getAllKeys()) data.ids.add(UUID.fromString(key));
            return data;
        });
        static Broken get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(FACTORY, "orionstech_drone_unlinks");
        }
        void mark(UUID id) { if (ids.add(id)) setDirty(); }
        boolean take(UUID id) {
            if (!ids.remove(id)) return false;
            setDirty();
            return true;
        }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            for (var id : ids) tag.putBoolean(id.toString(), true);
            return tag;
        }
    }

    static void message(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable("drone.orionstech." + key), true);
    }

    public static boolean clear(ServerPlayer player, ItemStack stack) {
        if (!stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().contains(KEY)) return false;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(KEY));
        message(player, "cleared");
        return true;
    }

    public static void click(ServerPlayer player, ItemStack stack, BlockPos pos) {
        var level = player.serverLevel();
        var port = DronePort.find(level, pos);
        if (port == null) return;
        if (port.peer != null) {
            if (port.unlink(level)) {
                CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(KEY));
                message(player, "unlinked");
            } else message(player, "busy");
            return;
        }
        if (!port.ready(level)) {
            message(player, "structure");
            return;
        }
        var selected = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(KEY);
        if (!selected.hasUUID("Id")) {
            selected.putUUID("Id", port.id);
            selected.putLong("Pos", pos.asLong());
            selected.putString("Dimension", level.dimension().location().toString());
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.put(KEY, selected));
            message(player, "origin");
            return;
        }
        BlockPos origin = BlockPos.of(selected.getLong("Pos"));
        if (!selected.getString("Dimension").equals(level.dimension().location().toString())) {
            message(player, "dimension");
            return;
        }
        if (origin.equals(pos)) {
            clear(player, stack);
            return;
        }
        var from = DronePort.find(level, origin);
        if (from == null || !from.id.equals(selected.getUUID("Id")) || !level.mayInteract(player, origin)
                || !player.mayUseItemAt(origin, Direction.UP, stack) || !from.pair(level, port)) {
            message(player, "unavailable");
            return;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(KEY));
        message(player, "linked");
    }
}
