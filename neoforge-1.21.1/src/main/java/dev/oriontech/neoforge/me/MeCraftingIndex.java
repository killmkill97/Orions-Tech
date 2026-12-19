package dev.oriontech.neoforge.me;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Durable reverse index from AE2 crafting jobs to pattern-buffer UUIDs. */
public final class MeCraftingIndex extends SavedData {
    private static final String NAME = "orionstech_me_crafting_index";
    private final Map<UUID, Set<UUID>> devicesByCraft = new HashMap<>();

    public static MeCraftingIndex get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                new Factory<>(MeCraftingIndex::new, MeCraftingIndex::load, null), NAME);
    }

    public Set<UUID> devices(UUID craft) {
        return Set.copyOf(devicesByCraft.getOrDefault(craft, Set.of()));
    }

    public void refresh(UUID craft, UUID device, boolean hasInputs) {
        var devices = devicesByCraft.get(craft);
        if (hasInputs) {
            if (devices == null) devicesByCraft.put(craft, devices = new HashSet<>());
            if (devices.add(device)) setDirty();
        } else if (devices != null && devices.remove(device)) {
            if (devices.isEmpty()) devicesByCraft.remove(craft);
            setDirty();
        }
    }

    public void indexDevice(UUID device, Collection<UUID> crafts) {
        for (var entry : new HashMap<>(devicesByCraft).entrySet()) {
            if (entry.getValue().contains(device) && !crafts.contains(entry.getKey()))
                refresh(entry.getKey(), device, false);
        }
        for (var craft : crafts) refresh(craft, device, true);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var list = new ListTag();
        for (var entry : devicesByCraft.entrySet()) {
            var value = new CompoundTag();
            value.putUUID("craft", entry.getKey());
            var devices = new ListTag();
            for (var id : entry.getValue()) {
                var ref = new CompoundTag();
                ref.putUUID("id", id);
                devices.add(ref);
            }
            value.put("devices", devices);
            list.add(value);
        }
        tag.put("jobs", list);
        return tag;
    }

    private static MeCraftingIndex load(CompoundTag tag, HolderLookup.Provider registries) {
        var result = new MeCraftingIndex();
        for (var raw : tag.getList("jobs", Tag.TAG_COMPOUND)) {
            var entry = (CompoundTag) raw;
            if (!entry.hasUUID("craft")) continue;
            var devices = result.devicesByCraft.computeIfAbsent(entry.getUUID("craft"), id -> new HashSet<>());
            for (var refRaw : entry.getList("devices", Tag.TAG_COMPOUND)) {
                var ref = (CompoundTag) refRaw;
                if (ref.hasUUID("id")) devices.add(ref.getUUID("id"));
            }
            if (devices.isEmpty()) result.devicesByCraft.remove(entry.getUUID("craft"));
        }
        return result;
    }
}
