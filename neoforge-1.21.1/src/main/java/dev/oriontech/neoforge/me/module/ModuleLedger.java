package dev.oriontech.neoforge.me.module;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Sparse server-wide index. Canceling a CPU can mark its unloaded machines without loading a chunk. */
public final class ModuleLedger extends SavedData {
    private final Map<UUID,Set<UUID>> pending = new HashMap<>();
    private final Set<UUID> canceled = new HashSet<>();
    private final Map<UUID,CompoundTag> recoveries = new HashMap<>();

    public static ModuleLedger get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
            new Factory<>(ModuleLedger::new,ModuleLedger::load,null),"orionstech_machine_modules");
    }

    public void add(UUID craft, UUID ticket) {
        pending.computeIfAbsent(craft,k -> new HashSet<>()).add(ticket);
        setDirty();
    }

    public void cancel(UUID craft) {
        var tickets = pending.get(craft);
        if (tickets != null && canceled.addAll(tickets)) setDirty();
    }

    public boolean canceled(UUID ticket) { return canceled.contains(ticket); }

    public void close(UUID craft, UUID ticket) {
        var tickets = pending.get(craft);
        if (tickets != null && tickets.remove(ticket) && tickets.isEmpty()) pending.remove(craft);
        canceled.remove(ticket);
        setDirty();
    }

    public UUID store(CompoundTag state) {
        var id = UUID.randomUUID();
        recoveries.put(id,state);
        setDirty();
        return id;
    }

    public CompoundTag recovery(UUID id) { return recoveries.get(id); }

    public void redeemed(UUID id) {
        recoveries.remove(id);
        setDirty();
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var tickets = new ListTag();
        pending.forEach((craft,ids) -> ids.forEach(id -> {
            var entry = new CompoundTag();
            entry.putUUID("craft",craft);
            entry.putUUID("ticket",id);
            entry.putBoolean("canceled",canceled.contains(id));
            tickets.add(entry);
        }));
        tag.put("tickets",tickets);
        var stored = new ListTag();
        recoveries.forEach((id,state) -> {
            var entry = new CompoundTag();
            entry.putUUID("id",id);
            entry.put("state",state.copy());
            stored.add(entry);
        });
        tag.put("recoveries",stored);
        return tag;
    }

    private static ModuleLedger load(CompoundTag tag, HolderLookup.Provider registries) {
        var ledger = new ModuleLedger();
        for (var value : tag.getList("tickets",Tag.TAG_COMPOUND)) {
            var entry = (CompoundTag)value;
            var id = entry.getUUID("ticket");
            ledger.pending.computeIfAbsent(entry.getUUID("craft"),k -> new HashSet<>()).add(id);
            if (entry.getBoolean("canceled")) ledger.canceled.add(id);
        }
        for (var value : tag.getList("recoveries",Tag.TAG_COMPOUND)) {
            var entry = (CompoundTag)value;
            ledger.recoveries.put(entry.getUUID("id"),entry.getCompound("state").copy());
        }
        return ledger;
    }
}
