package dev.kmutliblock.recipe;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Optional runtime callbacks used by scripting integrations; the common recipe engine has a no-op default. */
public interface MultiblockRecipeCallbackAdapter {
    boolean testCondition(MultiblockRecipe recipe, ApiMachineControllerBlockEntity controller, ServerLevel level, BlockPos pos);
    void invokeHook(String functionId, ApiMachineControllerBlockEntity controller, ServerLevel level, BlockPos pos,
            MultiblockRecipe recipe);
}
