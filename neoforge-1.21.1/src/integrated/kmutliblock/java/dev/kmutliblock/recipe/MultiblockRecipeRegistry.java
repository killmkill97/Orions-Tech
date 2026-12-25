package dev.kmutliblock.recipe;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** Live runtime recipes, intentionally independent from MC's Recipe serializer implementation. */
public final class MultiblockRecipeRegistry {
    private static final Map<ResourceLocation, MultiblockRecipe> BUILTIN_RECIPES = new LinkedHashMap<>();
    private static final Map<ResourceLocation, MultiblockRecipe> DATA_RECIPES = new LinkedHashMap<>();
    private static final Map<ResourceLocation, MultiblockRecipe> SCRIPT_RECIPES = new LinkedHashMap<>();
    private static final Map<ResourceLocation, List<MultiblockRecipe>> byMachine = new java.util.HashMap<>();
    private static Map<ResourceLocation, MultiblockRecipe> generatedRecipes = Map.of();

    public static synchronized void replaceGenerated(Map<ResourceLocation, MultiblockRecipe> recipes) {
        generatedRecipes = Map.copyOf(recipes);
        byMachine.clear();
    }

    private static Map<ResourceLocation, MultiblockRecipe> inherited = Map.of();

    public static synchronized void replaceInherited(Map<ResourceLocation, MultiblockRecipe> recipes) {
        inherited = new LinkedHashMap<>(recipes);
        byMachine.clear();
    }

    private MultiblockRecipeRegistry() { }

    /** Registers an addon recipe that survives datapack and KubeJS reloads. */
    public static synchronized void registerBuiltin(MultiblockRecipe recipe) {
        BUILTIN_RECIPES.put(recipe.id(), recipe);
        byMachine.clear();
    }

    public static synchronized void replaceData(Map<ResourceLocation, MultiblockRecipe> recipes) {
        generatedRecipes = Map.of();
        inherited = Map.of();
        DATA_RECIPES.clear();
        byMachine.clear();
        DATA_RECIPES.putAll(recipes);
    }
    public static synchronized void clearScriptRecipes() { SCRIPT_RECIPES.clear(); byMachine.clear(); }
    public static synchronized void registerScript(MultiblockRecipe recipe) { SCRIPT_RECIPES.put(recipe.id(), recipe); byMachine.clear(); }
    public static synchronized void removeScript(ResourceLocation id) { SCRIPT_RECIPES.remove(id); byMachine.clear(); }
    public static synchronized Optional<MultiblockRecipe> get(ResourceLocation id) {
        MultiblockRecipe recipe = SCRIPT_RECIPES.get(id);
        if (recipe == null) recipe = DATA_RECIPES.get(id);
        if (recipe == null) recipe = generatedRecipes.get(id);
        if (recipe == null) recipe = BUILTIN_RECIPES.get(id);
        if (recipe == null) recipe = inherited.get(id);
        return Optional.ofNullable(recipe);
    }
    public static synchronized List<MultiblockRecipe> forMultiblock(ResourceLocation id) {
        return byMachine.computeIfAbsent(id, machine -> {
            var recipes = all().stream().filter(recipe -> recipe.multiblockId().equals(machine));
            if (dev.oriontech.neoforge.ebf.EbfRuntime.TMC.equals(machine)) {
                // Prefer complete alloy formulas over smelting their individual constituents.
                recipes = recipes.sorted(java.util.Comparator.comparingInt((MultiblockRecipe r) -> r.itemInputs().size())
                        .reversed().thenComparing(MultiblockRecipe::id));
            } else if (dev.oriontech.neoforge.registry.ModLargeChemicalReactor.ID.equals(machine)) {
                // Prefer more specific inputs (zeolite over hydrated alumina, LPG over isobutene).
                // Stable ordering retains the existing priority among equally specific recipes.
                recipes = recipes.sorted(java.util.Comparator
                        .comparing((MultiblockRecipe r) -> inherited.containsKey(r.id()))
                        .thenComparingInt(r -> -(r.itemInputs().size() + r.fluidInputs().size())));
            }
            return recipes.toList();
        });
    }

    public static synchronized List<MultiblockRecipe> all() {
        Map<ResourceLocation, MultiblockRecipe> merged = new LinkedHashMap<>(BUILTIN_RECIPES);
        merged.putAll(generatedRecipes);
        merged.putAll(DATA_RECIPES);
        merged.putAll(SCRIPT_RECIPES);
        inherited.forEach(merged::putIfAbsent);
        return List.copyOf(merged.values());
    }
}
