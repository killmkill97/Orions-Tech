package dev.kmutliblock.kubejs;

import dev.latvian.mods.rhino.Function;
import dev.kmutliblock.multiblock.MultiblockDefinitions;
import dev.kmutliblock.multiblock.VariableType;
import net.minecraft.resources.ResourceLocation;

/** Global script API. Recipe registration is intended to be called from ServerEvents.recipes. */
public final class KmutliblockBindings {
    public ResourceLocation multiblock(String id, Function callback) {
        ResourceLocation resourceId = parseId(id, "multiblock id");
        KubeJSMultiblockDefinitionBuilder builder = new KubeJSMultiblockDefinitionBuilder(resourceId);
        KubeJSRuntime.invoke(callback, builder);
        MultiblockDefinitions.registerScriptDefinition(builder.build());
        return resourceId;
    }

    public KmutliblockBindings function(String id, Function callback) {
        KubeJSRuntime.registerFunction(parseId(id, "function id").toString(), callback);
        return this;
    }

    /** Registers an ordered collection of server-side actions using the function DSL. */
    public KmutliblockBindings Function(Function callback) {
        KubeJSRuntime.registerFunctionDsl(callback);
        return this;
    }

    public KubeJSRecipeBuilder recipe(String multiblockId, String category) {
        return new KubeJSRecipeBuilder(multiblockId, category, KubeJSRuntime.nextRecipeSequence());
    }

    public String[] variableTypes() {
        return java.util.Arrays.stream(VariableType.values())
                .map(type -> type.name().toLowerCase(java.util.Locale.ROOT)).toArray(String[]::new);
    }

    private static ResourceLocation parseId(String value, String kind) {
        ResourceLocation id = value == null ? null : ResourceLocation.tryParse(value.trim());
        if (id == null) throw new IllegalArgumentException("Invalid " + kind + ": " + value);
        return id;
    }
}
