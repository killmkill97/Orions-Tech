package dev.kmutliblock.kubejs;

import dev.latvian.mods.rhino.Function;
import dev.kmutliblock.recipe.MultiblockRecipe;
import dev.kmutliblock.recipe.MultiblockRecipeBuilder;
import dev.kmutliblock.recipe.MultiblockRecipeRegistry;
import net.minecraft.resources.ResourceLocation;

/** Fluent KubeJS facade over the common recipe data builder. */
public final class KubeJSRecipeBuilder {
    private final MultiblockRecipeBuilder builder;
    private final ResourceLocation generatedId;
    private ResourceLocation registeredId;
    private Function condition;

    public KubeJSRecipeBuilder(String multiblockId, String category, int sequence) {
        this.builder = new MultiblockRecipeBuilder(multiblockId, category);
        this.generatedId = ResourceLocation.fromNamespaceAndPath("orionstech", "kubejs/recipe_" + sequence);
    }

    public KubeJSRecipeBuilder id(String id) { this.builder.id(id); this.commit(); return this; }
    public KubeJSRecipeBuilder item_input(String spec) { this.builder.item_input(spec); this.commit(); return this; }
    public KubeJSRecipeBuilder fluid_input(String id, int amount) { this.builder.fluid_input(id, amount); this.commit(); return this; }
    public KubeJSRecipeBuilder item_output(String spec) { this.builder.item_output(spec); this.commit(); return this; }
    public KubeJSRecipeBuilder fluid_output(String id, int amount) { this.builder.fluid_output(id, amount); this.commit(); return this; }
    public KubeJSRecipeBuilder duration(int ticks) { this.builder.duration(ticks); this.commit(); return this; }
    public KubeJSRecipeBuilder energy_per_tick(long energy) { this.builder.energy_per_tick(energy); this.commit(); return this; }
    /** Restricts this recipe to a named structure registered on its multiblock. */
    public KubeJSRecipeBuilder structure(String structureId) { this.builder.structure(structureId); this.commit(); return this; }
    public KubeJSRecipeBuilder onStart(String id) { this.builder.onStart(id); this.commit(); return this; }
    public KubeJSRecipeBuilder onProcessingTick(String id) { this.builder.onProcessingTick(id); this.commit(); return this; }
    public KubeJSRecipeBuilder onFinish(String id) { this.builder.onFinish(id); this.commit(); return this; }
    public KubeJSRecipeBuilder onFail(String id) { this.builder.onFail(id); this.commit(); return this; }
    public KubeJSRecipeBuilder condition(Function callback) {
        this.condition = callback;
        this.commit();
        return this;
    }

    private void commit() {
        try {
            MultiblockRecipe recipe = this.builder.build(this.generatedId);
            if (this.registeredId != null && !this.registeredId.equals(recipe.id())) {
                MultiblockRecipeRegistry.removeScript(this.registeredId);
            }
            this.registeredId = recipe.id();
            MultiblockRecipeRegistry.registerScript(recipe);
            if (this.condition != null) KubeJSRuntime.registerCondition(recipe.id().toString(), this.condition);
        } catch (IllegalArgumentException exception) {
            if (exception.getMessage() == null
                    || (!exception.getMessage().startsWith("A multiblock recipe needs at least one item or fluid input")
                    && !exception.getMessage().startsWith("A multiblock recipe needs at least one item or fluid output"))) {
                throw exception;
            }
        }
    }
}
