package dev.kmutliblock.multiblock;

import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jetbrains.annotations.Nullable;

public record KeyDefinition(
        Set<ResourceLocation> blocks,
        Set<TagKey<Block>> tags,
        boolean air,
        boolean controller,
        @Nullable Direction facing
) {
    public KeyDefinition(Set<ResourceLocation> blocks, Set<TagKey<Block>> tags, boolean air, boolean controller) {
        this(blocks, tags, air, controller, null);
    }

    public boolean matchesFacing(BlockState state) {
        return facing == null || state.hasProperty(BlockStateProperties.FACING)
                && state.getValue(BlockStateProperties.FACING) == facing;
    }

    @Nullable public BlockState placement(Block block) {
        var state = block.defaultBlockState();
        if (facing == null) return state;
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, facing) : null;
    }
}
