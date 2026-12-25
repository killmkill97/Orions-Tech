package dev.spacedcore.space;

import dev.spacedcore.SpacedCore;
import java.io.IOException;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.util.RandomSource;

/** Server-thread catalog. An individual discovery retains its original deposit and timing. */
public final class AsteroidBelt {
    public record Body(UUID id, AsteroidConfig.Type type, String size, int total, int remaining,
                       int travelTicks, int miningTicks, boolean scanned, UUID observatory) {
        public Body(UUID id, AsteroidConfig.Type type, String size, int total, int remaining,
                    int travelTicks, int miningTicks, boolean scanned) {
            this(id, type, size, total, remaining, travelTicks, miningTicks, scanned, null);
        }
        public String code() { return id.toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT); }
        public boolean exhausted() { return remaining == 0; }
        private Body update(int left) {
            return new Body(id, type, size, total, left, travelTicks, miningTicks, true, observatory);
        }
    }

    private final Map<UUID, Body> bodies = new LinkedHashMap<>();
    // Reservations survive chunk unloads. Do not infer an idle target from an unloaded rocket.
    private final Map<UUID, UUID> flights = new LinkedHashMap<>();
    private final Runnable dirty;

    public void launch(UUID rocket, UUID target) {
        if (!target.equals(flights.put(rocket, target))) dirty.run();
    }

    public void release(UUID rocket) {
        if (flights.remove(rocket) != null) dirty.run();
    }

    public void forEachFlight(java.util.function.BiConsumer<UUID, UUID> visitor) {
        flights.forEach(visitor);
    }

    public Set<UUID> assigned() { return new HashSet<>(flights.values()); }

    ListTag saveFlights() {
        var list = new ListTag();
        flights.forEach((rocket, target) -> {
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.putUUID("Rocket", rocket);
            tag.putUUID("Target", target);
            list.add(tag);
        });
        return list;
    }

    private void loadFlights(ListTag list, Set<UUID> retired) {
        for (int i = 0; i < list.size(); i++) {
            var tag = list.getCompound(i);
            if (tag.hasUUID("Rocket") && tag.hasUUID("Target") && !retired.contains(tag.getUUID("Target"))) {
                flights.put(tag.getUUID("Rocket"), tag.getUUID("Target"));
            }
        }
    }
    private long revision;
    private long catalogRevision;
    private final ListTag unavailable = new ListTag();

    AsteroidBelt(Runnable dirty) { this.dirty = dirty; }

    public Body get(UUID id) { return bodies.get(id); }
    public Collection<Body> bodies() { return bodies.values(); }
    public long revision() { return revision; }
    public long catalogRevision() { return catalogRevision; }
    public boolean full() { return bodies.size() >= AsteroidConfig.limit(); }

    private void changed() {
        catalogRevision++;
        revision++;
        dirty.run();
    }

    public Body discover(RandomSource random) {
        return discover(random, null);
    }

    public Body discover(RandomSource random, UUID source) {
        return discover(random, source, Set.of());
    }

    public Body discover(RandomSource random, UUID source, Set<String> discard) {
        if (full()) return null;
        Body body = AsteroidConfig.discover(random, source);
        // A discarded roll still costs the complete search. Never expose it to another station.
        if (discard.contains(body.type.id())) return null;
        bodies.put(body.id, body);
        changed();
        return body;
    }

    public boolean scan(UUID id) {
        Body body = get(id);
        if (body == null || body.scanned) return false;
        bodies.put(id, body.update(body.remaining));
        changed();
        return true;
    }

    /** Empty type selects every scanned deposit. Flight reservations live until landing. */
    public int deleteScanned(String type) {
        int before = bodies.size();
        bodies.values().removeIf(body -> body.scanned && (type.isEmpty() || type.equals(body.type.id())));
        int removed = before - bodies.size();
        if (removed > 0) changed();
        return removed;
    }

    public boolean delete(UUID id) {
        Body body = get(id);
        if (body == null || !body.exhausted()) return false;
        bodies.remove(id);
        changed();
        return true;
    }

    /** Each drill spends one attempt, including attempts that yielded no items. */
    public void mined(Body body, int attempts) {
        if (get(body.id) != body || !body.scanned || attempts < 1 || attempts > body.remaining) {
            throw new IllegalStateException("Invalid asteroid mining batch");
        }
        bodies.put(body.id, body.update(body.remaining - attempts));
        revision++;
        dirty.run();
    }

    ListTag save() {
        // Keep snapshots whose item providers are temporarily absent, so a later load can recover them.
        ListTag list = unavailable.copy();
        for (Body body : bodies.values()) list.add(StringTag.valueOf(AsteroidConfig.GSON.toJson(body)));
        return list;
    }

    void load(ListTag list, ListTag reservations, boolean migrate) {
        var retired = new HashSet<UUID>();
        List<AsteroidConfig.Type> obsolete = List.of();
        if (migrate && !list.isEmpty()) {
            try {
                obsolete = AsteroidConfig.previousDefaults().types();
            } catch (IOException error) {
                SpacedCore.LOGGER.error("Cannot check legacy asteroid types, keeping all deposits.", error);
            }
        }
        for (int i = 0; i < list.size(); i++) {
            try {
                Body body = AsteroidConfig.GSON.fromJson(list.getString(i), Body.class);
                if (body.id == null || body.total < 1 || body.remaining < 0 || body.remaining > body.total
                        || body.travelTicks < 1 || body.miningTicks < 1 || body.size.length() > 32) {
                    throw new IllegalArgumentException("Invalid deposit");
                }
                // Type codes M/C/S are reused. Match the saved resource table, not just the code.
                if (obsolete.contains(body.type)) {
                    retired.add(body.id);
                    continue;
                }
                body.type.validate();
                bodies.put(body.id, body);
                catalogRevision++;
                revision++;
            } catch (RuntimeException error) {
                unavailable.add(list.get(i).copy());
                SpacedCore.LOGGER.error("Asteroid {} unavailable. Original snapshot will be preserved.", i, error);
            }
        }
        loadFlights(reservations, retired);
        if (!retired.isEmpty()) dirty.run();
    }
}
