package dev.spacedcore.multiblock;

import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

public record KeyDefinition(
        Set<ResourceLocation> blocks,
        Set<TagKey<Block>> tags,
        boolean air,
        boolean controller
) {
}
