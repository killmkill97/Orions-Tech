package dev.kmutliblock.multiblock;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.recipe.MultiblockRecipe;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/** Optional Java add-on hooks around the common validator and recipe progress. */
public interface MultiblockRuntimeBehavior {
    enum ProcessingResult {
        CONTINUE,
        ABORT,
        DESTROY_CONTROLLER
    }

    default @Nullable Component validateFormation(ServerLevel level, ApiMachineControllerBlockEntity controller,
            Direction facing, StructureDefinition structure) {
        return null;
    }

    /** Called only after the recipe can produce output and has paid this tick's recipe energy. */
    default ProcessingResult beforeRecipeProgress(ServerLevel level, ApiMachineControllerBlockEntity controller,
            MultiblockRecipe recipe) {
        return ProcessingResult.CONTINUE;
    }
}
