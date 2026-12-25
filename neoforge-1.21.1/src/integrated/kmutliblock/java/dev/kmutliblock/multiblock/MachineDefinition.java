package dev.kmutliblock.multiblock;

import dev.oriontech.neoforge.pressure.PressureRequirement;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Immutable multiblock definition shared by data and script front ends. */
public final class MachineDefinition {
    private final ResourceLocation id;
    private final ResourceLocation controllerMachineId;
    private final Component displayName;
    private final Map<String, StructureDefinition> structures;
    private final Map<String, VariableDefinition> variables;
    private final ResourceLocation machineFrontTexture;
    private final ResourceLocation machineBaseTexture;
    private final PressureRequirement pressure;
    private final long microHuPerFe;
    private final int heatCapacity;
    public long microHuPerFe() { return microHuPerFe; }
    public int heatCapacity() { return heatCapacity; }

    public PressureRequirement pressure() { return pressure; }

    public MachineDefinition(ResourceLocation id, ResourceLocation controllerMachineId, Component displayName,
            Map<String, StructureDefinition> structures, Map<String, VariableDefinition> variables) {
        this(id, controllerMachineId, displayName, structures, variables, null, null);
    }

    public MachineDefinition(ResourceLocation id, ResourceLocation controllerMachineId, Component displayName,
            Map<String, StructureDefinition> structures, Map<String, VariableDefinition> variables,
            ResourceLocation machineFrontTexture, ResourceLocation machineBaseTexture) {
        this(id, controllerMachineId, displayName, structures, variables, machineFrontTexture, machineBaseTexture, null, 0, 0);
    }

    public MachineDefinition(ResourceLocation id, ResourceLocation controllerMachineId, Component displayName,
            Map<String, StructureDefinition> structures, Map<String, VariableDefinition> variables,
            ResourceLocation machineFrontTexture, ResourceLocation machineBaseTexture, PressureRequirement pressure,
            int heatCapacity, long microHuPerFe) {
        if (heatCapacity < 0 || microHuPerFe < 0) throw new IllegalArgumentException("Invalid thermal parameters");
        this.heatCapacity = heatCapacity;
        this.microHuPerFe = microHuPerFe;
        this.pressure = pressure;
        if (structures.isEmpty()) throw new IllegalArgumentException("A multiblock needs at least one structure");
        this.id = id;
        this.controllerMachineId = controllerMachineId;
        this.displayName = displayName;
        this.structures = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(structures));
        this.variables = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(variables));
        this.machineFrontTexture = machineFrontTexture;
        this.machineBaseTexture = machineBaseTexture;
    }

    /** Compatibility constructor for the original one-pattern JSON format. */
    public MachineDefinition(ResourceLocation id, ResourceLocation controllerMachineId, Component displayName,
            ResourceLocation casing, net.minecraft.core.BlockPos controllerOffset, List<List<String>> layers,
            Map<Character, KeyDefinition> keys, java.util.Set<Character> replaceableKeys,
            java.util.Set<PartRole> allowedParts, Map<Character, java.util.Set<PartRole>> keyAllowedParts,
            Map<Character, VoltageTierRange> keyVoltageRanges, Map<PartRole, Integer> minimumParts,
            Map<PartRole, Integer> maximumParts) {
        this(id, controllerMachineId, displayName,
                Map.of("main", new StructureDefinition("main", casing, controllerOffset, layers, keys,
                        replaceableKeys, allowedParts, keyAllowedParts, keyVoltageRanges, Map.of(), minimumParts, maximumParts)),
                Map.of());
    }

    public ResourceLocation id() { return this.id; }
    public ResourceLocation controllerMachineId() { return this.controllerMachineId; }
    public Component displayName() { return this.displayName; }
    public Map<String, StructureDefinition> structures() { return this.structures; }
    public Map<String, VariableDefinition> variables() { return this.variables; }
    public ResourceLocation machineFrontTexture() { return this.machineFrontTexture; }
    public ResourceLocation machineBaseTexture() { return this.machineBaseTexture; }

    public StructureDefinition defaultStructure() {
        return this.structures.getOrDefault("main", this.structures.values().iterator().next());
    }
    public StructureDefinition structure(String id) { return this.structures.get(id); }

    // Legacy accessors intentionally delegate to the default structure.
    public ResourceLocation casing() { return this.defaultStructure().casing(); }
    public net.minecraft.core.BlockPos controllerOffset() { return this.defaultStructure().controllerOffset(); }
    public List<List<String>> layers() { return this.defaultStructure().layers(); }
    public Map<Character, KeyDefinition> keys() { return this.defaultStructure().keys(); }
    public java.util.Set<Character> replaceableKeys() { return this.defaultStructure().replaceableKeys(); }
    public java.util.Set<PartRole> allowedParts() { return this.defaultStructure().allowedParts(); }
    public Map<Character, java.util.Set<PartRole>> keyAllowedParts() { return this.defaultStructure().keyAllowedParts(); }
    public Map<Character, VoltageTierRange> keyVoltageRanges() { return this.defaultStructure().keyVoltageRanges(); }
    public Map<PartRole, Integer> minimumParts() { return this.defaultStructure().minimumParts(); }
    public Map<PartRole, Integer> maximumParts() { return this.defaultStructure().maximumParts(); }
    public int height() { return this.defaultStructure().height(); }
    public int depth() { return this.defaultStructure().depth(); }
    public int width() { return this.defaultStructure().width(); }
    public char keyAt(int x, int y, int z) { return this.defaultStructure().keyAt(x, y, z); }
}
