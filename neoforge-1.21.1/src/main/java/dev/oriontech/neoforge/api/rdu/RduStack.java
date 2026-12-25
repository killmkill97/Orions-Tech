package dev.oriontech.neoforge.api.rdu;

import java.util.Map;
import java.util.Objects;

/** Immutable quantity and source. A zero amount can still identify a bound storage device. */
public record RduStack(RduType type, long amount, Map<String, String> source) {
    public RduStack {
        Objects.requireNonNull(type);
        if (amount < 0) throw new IllegalArgumentException("Negative RDU amount");
        source = Map.copyOf(source);
    }

    public static RduStack astronomical(long amount, String system, String planet) {
        return new RduStack(RduTypes.ASTRONOMICAL, amount, Map.of("system", system, "planet", planet));
    }

    public RduStack withAmount(long value) {
        return new RduStack(type, value, source);
    }

    public boolean matches(RduStack other) {
        return type.equals(other.type) && source.equals(other.source);
    }
}
