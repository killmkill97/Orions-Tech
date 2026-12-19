package dev.kmutliblock.multiblock;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

public final class MultiblockDefinitions {
    private static final Map<ResourceLocation, MachineDefinition> DATA_DEFINITIONS = new LinkedHashMap<>();
    private static final Map<ResourceLocation, MachineDefinition> BUILTIN_DEFINITIONS = new LinkedHashMap<>();
    private static final Map<ResourceLocation, MachineDefinition> SCRIPT_DEFINITIONS = new LinkedHashMap<>();

    private MultiblockDefinitions() {
    }

    public static synchronized void replaceData(Map<ResourceLocation, MachineDefinition> definitions) {
        DATA_DEFINITIONS.clear();
        DATA_DEFINITIONS.putAll(definitions);
    }

    public static synchronized void clearScriptDefinitions() {
        SCRIPT_DEFINITIONS.clear();
    }

    /** Java add-on definitions survive data and KubeJS recipe reloads. */
    public static synchronized void registerBuiltinDefinition(MachineDefinition definition) {
        BUILTIN_DEFINITIONS.put(definition.id(), definition);
    }

    public static synchronized void registerScriptDefinition(MachineDefinition definition) {
        SCRIPT_DEFINITIONS.put(definition.id(), definition);
    }

    public static synchronized void unregisterScriptDefinition(ResourceLocation id) {
        SCRIPT_DEFINITIONS.remove(id);
    }

    public static synchronized boolean hasScriptDefinition(ResourceLocation id) {
        return SCRIPT_DEFINITIONS.containsKey(id);
    }

    public static synchronized Optional<MachineDefinition> get(ResourceLocation id) {
        MachineDefinition script = SCRIPT_DEFINITIONS.get(id);
        if (script != null) return Optional.of(script);
        MachineDefinition data = DATA_DEFINITIONS.get(id);
        return Optional.ofNullable(data == null ? BUILTIN_DEFINITIONS.get(id) : data);
    }

    public static synchronized List<MachineDefinition> all() {
        Map<ResourceLocation, MachineDefinition> merged = new LinkedHashMap<>(BUILTIN_DEFINITIONS);
        merged.putAll(DATA_DEFINITIONS);
        merged.putAll(SCRIPT_DEFINITIONS);
        return List.copyOf(merged.values());
    }
}
