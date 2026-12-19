package dev.kmutliblock.multiblock;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Builds a definition for the same runtime as KubeJS and JSON. */
public final class MultiblockDefinitionBuilder {
    private final ResourceLocation id;
    private ResourceLocation controllerMachineId;
    private Component displayName;
    private ResourceLocation machineFrontTexture;
    private ResourceLocation machineBaseTexture;
    private final Map<String, StructureDefinition> structures = new LinkedHashMap<>();
    private final Map<String, VariableDefinition> variables = new LinkedHashMap<>();

    public MultiblockDefinitionBuilder(ResourceLocation id) {
        this.id = id;
        this.controllerMachineId = id;
        this.displayName = Component.literal(id.toString());
    }

    public MultiblockDefinitionBuilder machineNbt(ResourceLocation value) {
        this.controllerMachineId = value;
        return this;
    }

    public MultiblockDefinitionBuilder displayName(String value) {
        this.displayName = Component.literal(value);
        return this;
    }

    public MultiblockDefinitionBuilder displayName(Component value) {
        this.displayName = value;
        return this;
    }

    public MultiblockDefinitionBuilder machineFrontTexture(ResourceLocation value) {
        this.machineFrontTexture = value;
        return this;
    }

    public MultiblockDefinitionBuilder machineBaseTexture(ResourceLocation value) {
        this.machineBaseTexture = value;
        return this;
    }

    public MultiblockDefinitionBuilder structure(StructureDefinition structure) {
        if (this.structures.putIfAbsent(structure.id(), structure) != null) {
            throw new IllegalArgumentException("Duplicate structure id: " + structure.id());
        }
        return this;
    }

    public MultiblockDefinitionBuilder var(String id, String type, Object defaultValue) {
        VariableDefinition definition = new VariableDefinition(id, VariableType.parse(type), defaultValue);
        if (this.variables.putIfAbsent(id, definition) != null) {
            throw new IllegalArgumentException("Duplicate variable id: " + id);
        }
        return this;
    }

    public MachineDefinition build() {
        return new MachineDefinition(this.id, this.controllerMachineId, this.displayName, this.structures, this.variables,
                this.machineFrontTexture, this.machineBaseTexture);
    }
}
