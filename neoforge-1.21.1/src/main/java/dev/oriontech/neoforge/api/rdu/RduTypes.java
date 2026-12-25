package dev.oriontech.neoforge.api.rdu;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;

public final class RduTypes {
    private static final Map<ResourceLocation, RduType> TYPES = new ConcurrentHashMap<>();
    public static final RduType ASTRONOMICAL = register(ResourceLocation.parse("orionstech:astronomical"), "RDU-A");

    private RduTypes() {}

    public static RduType register(ResourceLocation id, String unit) {
        RduType type = new RduType(id, unit);
        if (TYPES.putIfAbsent(id, type) != null) throw new IllegalArgumentException("Duplicate RDU type " + id);
        return type;
    }

    public static Optional<RduType> find(ResourceLocation id) {
        return Optional.ofNullable(TYPES.get(id));
    }
}
