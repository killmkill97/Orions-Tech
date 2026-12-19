package dev.spacedcore.space;

import java.math.BigInteger;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;

/** Overflow-safe bulk-resource inventory. The canonical unit is one kilogram. */
public final class OrbitalResourceStore {
    private final Map<String, BigInteger> resources = new LinkedHashMap<>();

    public Map<String, BigInteger> contents() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(this.resources));
    }

    public BigInteger amount(String resource) {
        return this.resources.getOrDefault(normalize(resource), BigInteger.ZERO);
    }

    public void add(String resource, BigInteger kilograms) {
        String key = normalize(resource);
        BigInteger value = sanitize(kilograms);
        if (key.isBlank() || value.signum() <= 0) {
            return;
        }
        this.resources.merge(key, value, BigInteger::add);
    }

    /** Removes up to the requested amount and returns the amount actually removed. */
    public BigInteger remove(String resource, BigInteger requestedKilograms) {
        String key = normalize(resource);
        BigInteger requested = sanitize(requestedKilograms);
        BigInteger stored = this.amount(key);
        BigInteger removed = stored.min(requested);
        if (removed.signum() <= 0) {
            return BigInteger.ZERO;
        }
        BigInteger remaining = stored.subtract(removed);
        if (remaining.signum() == 0) {
            this.resources.remove(key);
        } else {
            this.resources.put(key, remaining);
        }
        return removed;
    }

    public void moveAllTo(OrbitalResourceStore destination) {
        if (destination == null || destination == this) {
            return;
        }
        for (Map.Entry<String, BigInteger> entry : this.contents().entrySet()) {
            destination.add(entry.getKey(), entry.getValue());
        }
        this.resources.clear();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        this.resources.forEach((resource, amount) -> tag.putString(resource, amount.toString()));
        return tag;
    }

    public static OrbitalResourceStore load(CompoundTag tag) {
        OrbitalResourceStore store = new OrbitalResourceStore();
        if (tag == null) {
            return store;
        }
        for (String resource : tag.getAllKeys()) {
            store.add(resource, CelestialMass.parseKilograms(tag.getString(resource)));
        }
        return store;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private static BigInteger sanitize(BigInteger value) {
        return value == null || value.signum() < 0 ? BigInteger.ZERO : value;
    }
}
