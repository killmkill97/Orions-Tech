package dev.kmutliblock.recipe;

import dev.kmutliblock.Kmutliblock;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

public final class MultiblockRecipeCallbacks {
    private static final MultiblockRecipeCallbackAdapter NO_OP = new MultiblockRecipeCallbackAdapter() {
        @Override public boolean testCondition(MultiblockRecipe recipe, ApiMachineControllerBlockEntity controller, ServerLevel level, BlockPos pos) {
            return true;
        }
        @Override public void invokeHook(String id, ApiMachineControllerBlockEntity controller, ServerLevel level, BlockPos pos,
                MultiblockRecipe recipe) { }
    };
    private static final Map<String, Hook> JAVA_HOOKS = new ConcurrentHashMap<>();
    private static volatile MultiblockRecipeCallbackAdapter adapter = NO_OP;
    private MultiblockRecipeCallbacks() { }

    @FunctionalInterface
    public interface Hook {
        void run(ApiMachineControllerBlockEntity controller, ServerLevel level, BlockPos pos, MultiblockRecipe recipe);
    }

    /** Registers a named addon hook usable by Java, KubeJS and JSON recipes. */
    public static void registerHook(ResourceLocation id, Hook hook) {
        JAVA_HOOKS.put(id.toString(), Objects.requireNonNull(hook));
    }

    public static void install(MultiblockRecipeCallbackAdapter runtime) { adapter = runtime == null ? NO_OP : runtime; }
    public static boolean testCondition(MultiblockRecipe recipe, ApiMachineControllerBlockEntity controller, ServerLevel level, BlockPos pos) {
        return (recipe.requiredStructureId().isEmpty() || recipe.requiredStructureId().equals(controller.formedStructureId()))
                && adapter.testCondition(recipe, controller, level, pos);
    }
    public static void invokeHook(String id, ApiMachineControllerBlockEntity controller, ServerLevel level, BlockPos pos,
            MultiblockRecipe recipe) {
        if (id == null || id.isBlank()) return;
        Hook hook = JAVA_HOOKS.get(id);
        if (hook == null) {
            adapter.invokeHook(id, controller, level, pos, recipe);
            return;
        }
        try {
            hook.run(controller, level, pos, recipe);
        } catch (RuntimeException exception) {
            Kmutliblock.LOGGER.error("Kmutliblock Java hook {} failed", id, exception);
        }
    }
}
