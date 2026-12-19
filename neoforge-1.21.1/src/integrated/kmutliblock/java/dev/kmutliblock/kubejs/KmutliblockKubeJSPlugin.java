package dev.kmutliblock.kubejs;

import dev.latvian.mods.kubejs.plugin.ClassFilter;
import dev.latvian.mods.kubejs.plugin.KubeJSPlugin;
import dev.latvian.mods.kubejs.recipe.RecipesKubeEvent;
import dev.latvian.mods.kubejs.script.BindingRegistry;
import dev.latvian.mods.kubejs.script.ScriptManager;

/** Discovery entrypoint for the optional KubeJS integration. */
public final class KmutliblockKubeJSPlugin implements KubeJSPlugin {
    @Override
    public void registerClasses(ClassFilter filter) {
        filter.allow(KmutliblockBindings.class);
        filter.allow(KubeJSMultiblockDefinitionBuilder.class);
        filter.allow(KubeJSRecipeBuilder.class);
        filter.allow(KubeJSFunctionDefinitionBuilder.class);
        filter.allow(KubeJSRuntime.ConditionContext.class);
        filter.allow(KubeJSRuntime.HookContext.class);
        filter.allow(KubeJSRuntime.ReadOnlyVariableAccess.class);
        filter.allow(KubeJSRuntime.RecipeVariableAccess.class);
    }

    @Override
    public void registerBindings(BindingRegistry registry) {
        if (!registry.type().isServer()) return;
        KubeJSRuntime.install(registry.context());
        KmutliblockBindings api = new KmutliblockBindings();
        registry.add("Kmutliblock", api);
    }

    @Override
    public void beforeScriptsLoaded(ScriptManager manager) {
        if (manager.scriptType.isServer()) KubeJSRuntime.resetScriptState();
    }

    @Override
    public void beforeRecipeLoading(RecipesKubeEvent event,
            dev.latvian.mods.kubejs.core.RecipeManagerKJS recipeManager,
            java.util.Map<net.minecraft.resources.ResourceLocation, com.google.gson.JsonElement> json) {
        KubeJSRuntime.beginRecipeReload();
    }
}
