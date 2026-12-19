package dev.kmutliblock.kubejs;

import dev.kmutliblock.multiblock.MachineDefinition;
import dev.kmutliblock.multiblock.MultiblockDefinitionBuilder;
import dev.kmutliblock.multiblock.MultiblockReloadListener;
import net.minecraft.resources.ResourceLocation;

/** Script-facing adapter that turns JS structure objects into the shared immutable schema. */
public final class KubeJSMultiblockDefinitionBuilder {
    private final MultiblockDefinitionBuilder builder;

    public KubeJSMultiblockDefinitionBuilder(ResourceLocation id) {
        this.builder = new MultiblockDefinitionBuilder(id);
    }

    public KubeJSMultiblockDefinitionBuilder machine_nbt(String id) {
        this.builder.machineNbt(parseResourceLocation(id, "machine_nbt"));
        return this;
    }

    public KubeJSMultiblockDefinitionBuilder display_name(String name) {
        this.builder.displayName(name == null ? "" : name);
        return this;
    }

    public KubeJSMultiblockDefinitionBuilder machine_front(String texture) {
        this.builder.machineFrontTexture(parseResourceLocation(texture, "machine_front"));
        return this;
    }

    public KubeJSMultiblockDefinitionBuilder machine_base(String texture) {
        this.builder.machineBaseTexture(parseResourceLocation(texture, "machine_base"));
        return this;
    }

    public KubeJSMultiblockDefinitionBuilder structure(String id, Object structure) {
        com.google.gson.JsonElement json = KubeJSRuntime.jsonData(structure).value();
        if (!json.isJsonObject()) throw new IllegalArgumentException("Structure " + id + " must be an object");
        this.builder.structure(MultiblockReloadListener.parseStructure(id, json.getAsJsonObject()));
        return this;
    }

    public KubeJSMultiblockDefinitionBuilder var(String id, String type, Object defaultValue) {
        this.builder.var(id, type, defaultValue);
        return this;
    }

    public MachineDefinition build() { return this.builder.build(); }

    private static ResourceLocation parseResourceLocation(String value, String field) {
        ResourceLocation id = value == null ? null : ResourceLocation.tryParse(value.trim());
        if (id == null) throw new IllegalArgumentException("Invalid " + field + " resource location: " + value);
        return id;
    }
}
