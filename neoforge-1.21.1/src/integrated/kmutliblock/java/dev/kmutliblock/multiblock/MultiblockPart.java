package dev.kmutliblock.multiblock;

import dev.kmutliblock.voltage.NFVoltageTier;
import net.minecraft.core.BlockPos;

public interface MultiblockPart {
    PartRole role();

    NFVoltageTier tier();

    BlockPos partPos();

    default boolean isAvailableForMultiblock() {
        return true;
    }
}
