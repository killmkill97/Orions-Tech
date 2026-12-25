package dev.kmutliblock.block;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** Controller identity for tools, including machines with their own storage and tick logic. */
public interface MultiblockController {
    @Nullable ResourceLocation machineId();
}
