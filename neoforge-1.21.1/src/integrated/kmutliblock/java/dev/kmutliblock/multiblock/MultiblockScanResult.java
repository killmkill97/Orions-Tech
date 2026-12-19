package dev.kmutliblock.multiblock;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public record MultiblockScanResult(
        ResourceLocation machineId,
        boolean formed,
        List<BlockPos> partPositions,
        Map<PartRole, Integer> partCounts,
        List<Component> errors
) {
    public static MultiblockScanResult missing(ResourceLocation machineId, Component error) {
        return new MultiblockScanResult(machineId, false, List.of(), Map.of(), List.of(error));
    }
}
