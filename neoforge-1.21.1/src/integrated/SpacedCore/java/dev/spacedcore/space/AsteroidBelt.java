package dev.spacedcore.space;

import dev.spacedcore.SpacedCore;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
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

    public java.util.Set<UUID> assigned() { return new java.util.HashSet<>(flights.values()); }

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

    void loadFlights(ListTag list) {
        for (int i = 0; i < list.size(); i++) {
            var tag = list.getCompound(i);
            if (tag.hasUUID("Rocket") && tag.hasUUID("Target")) flights.put(tag.getUUID("Rocket"), tag.getUUID("Target"));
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
        if (full()) return null;
        Body body = AsteroidConfig.discover(random, source);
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

    void load(ListTag list) {
        for (int i = 0; i < list.size(); i++) {
            try {
                Body body = AsteroidConfig.GSON.fromJson(list.getString(i), Body.class);
                if (body.id == null || body.total < 1 || body.remaining < 0 || body.remaining > body.total
                        || body.travelTicks < 1 || body.miningTicks < 1 || body.size.length() > 32) {
                    throw new IllegalArgumentException("Invalid deposit");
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
    }
}
