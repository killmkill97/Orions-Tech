package dev.oriontech.neoforge.machine;

import dev.oriontech.neoforge.validation.LoadedChunkAccess;
import dev.oriontech.neoforge.validation.SectionWatch;
import dev.oriontech.neoforge.validation.ShadowValidation;
import dev.oriontech.neoforge.validation.WatchedSection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Environmental ingredients occupy distinct adjacent faces. No inventory or tank is exposed for them. */
final class RockGenerator implements SectionWatch.Subscriber {
    private final BlockPos[] faces = new BlockPos[6];
    private final BlockState[] states = new BlockState[6];
    private final WatchedSection[] local = new WatchedSection[2];
    private final int polledFaces;
    private boolean dirty = true;
    private int tier = -1;
    private ProcessingRecipe selected;
    private boolean selectionUpdated;
    String running = "";

    RockGenerator(BlockPos pos) {
        int poll = 0;
        for (var direction : Direction.values()) {
            int index = direction.ordinal();
            var face = faces[index] = pos.relative(direction);
            // Cross-chunk neighbors can unload independently. Never retain a foreign chunk or section.
            if (ShadowValidation.DISABLED || (face.getX() >> 4) != (pos.getX() >> 4)
                    || (face.getZ() >> 4) != (pos.getZ() >> 4)) poll |= 1 << index;
        }
        polledFaces = poll;
    }

    @Override public void changed(long section, int index, boolean entityOnly) {
        if (entityOnly || dirty) return;
        for (var face : faces) {
            int localIndex = (face.getX() & 15) | ((face.getZ() & 15) << 4) | ((face.getY() & 15) << 8);
            if (localIndex == index && SectionPos.asLong(face) == section) {
                dirty = true;
                return;
            }
        }
    }

    @Override public void invalidateSection(long section) { dirty = true; }

    void close() {
        for (int i = 0; i < local.length; i++) {
            if (local[i] != null) local[i].unsubscribe(this);
            local[i] = null;
        }
        dirty = true;
    }

    private void watch(WatchedSection field, BlockPos pos) {
        // The six neighbors intersect at most two consecutive sections within the machine chunk.
        int i = (pos.getY() >> 4) & 1;
        if (local[i] == field) return;
        if (local[i] != null) local[i].unsubscribe(this);
        field.subscribe(SectionPos.asLong(pos), this);
        local[i] = field;
    }

    ProcessingRecipe select(ServerLevel level, List<ProcessingRecipe> recipes, int voltageTier) {
        boolean refresh = dirty || tier != voltageTier;
        for (int mask = dirty ? 63 : polledFaces; mask != 0; mask &= mask - 1) {
            int index = Integer.numberOfTrailingZeros(mask);
            var pos = faces[index];
            BlockState state = Blocks.AIR.defaultBlockState();
            if (!level.isOutsideBuildHeight(pos)) {
                var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                if (chunk == null || chunk instanceof LoadedChunkAccess loaded && !loaded.orionstech$isLoaded()) {
                    dirty = true;
                    return null;
                }
                if ((polledFaces & (1 << index)) == 0)
                    watch((WatchedSection) chunk.getSection(chunk.getSectionIndex(pos.getY())), pos);
                state = chunk.getBlockState(pos);
            }
            if (states[index] != state) {
                states[index] = state;
                refresh = true;
            }
        }
        selectionUpdated = refresh;
        if (refresh) {
            dirty = false;
            tier = voltageTier;
            selected = null;
            for (var recipe : recipes) {
                if (recipe.tier().ordinal() <= tier && matches(recipe, 0, 0)) {
                    selected = recipe;
                    break;
                }
            }
        }
        return selected;
    }

    boolean waitingForChunk() { return dirty; }
    boolean selectionUpdated() { return selectionUpdated; }

    // Backtrack over at most six faces so overlapping tags cannot use the same block twice.
    private boolean matches(ProcessingRecipe recipe, int ingredient, int used) {
        int fluid = ingredient - recipe.itemsIn().size();
        if (fluid == recipe.fluidIngredients().size()) return true;
        for (int i = 0; i < faces.length; i++) {
            if ((used & (1 << i)) != 0) continue;
            var state = states[i];
            if (fluid < 0) {
                if (state.isAir() || !recipe.itemsIn().get(ingredient).matches(new ItemStack(state.getBlock()))) continue;
            } else {
                var source = state.getFluidState();
                if (!(state.getBlock() instanceof LiquidBlock) || !source.isSource()) continue;
                var input = recipe.fluidIngredients().get(fluid);
                if (input.tag() == null ? source.getType() != input.exact().getFluid() : !source.is(input.tag())) continue;
            }
            if (matches(recipe, ingredient + 1, used | (1 << i))) return true;
        }
        return false;
    }
}
