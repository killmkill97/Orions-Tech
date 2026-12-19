package dev.spacedcore.multiblock;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

public final class MultiblockDefinitions {
    private static final Map<ResourceLocation, MachineDefinition> DEFINITIONS = new LinkedHashMap<>();

    private MultiblockDefinitions() {
    }

    public static synchronized void replace(Map<ResourceLocation, MachineDefinition> definitions) {
        DEFINITIONS.clear();
        DEFINITIONS.putAll(definitions);
    }

    public static synchronized Optional<MachineDefinition> get(ResourceLocation id) {
        return Optional.ofNullable(DEFINITIONS.get(id));
    }
}
