package dev.spacedcore.room;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** Registration point for clean rooms, cryogenic rooms and later environmental rooms. */
public final class RoomRegistry {
    private static final Map<ResourceLocation, RoomDefinition> DEFINITIONS = new LinkedHashMap<>();

    private RoomRegistry() {
    }

    public static synchronized void register(RoomDefinition definition) {
        RoomDefinition previous = DEFINITIONS.putIfAbsent(definition.id(), definition);
        if (previous != null) {
            throw new IllegalStateException("Duplicate room type: " + definition.id());
        }
    }

    public static synchronized Optional<RoomDefinition> get(ResourceLocation id) {
        return Optional.ofNullable(DEFINITIONS.get(id));
    }
}
