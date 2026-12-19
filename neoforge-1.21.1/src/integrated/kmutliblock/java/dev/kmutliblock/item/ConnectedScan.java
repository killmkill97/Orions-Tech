package dev.kmutliblock.item;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;

/** One server-side breadth-first search. Only packed coordinates survive between ticks. */
final class ConnectedScan {
    static final int SLICE = 256;

    final ResourceKey<Level> dimension;
    final Block target;
    private final LongArrayFIFOQueue frontier = new LongArrayFIFOQueue();
    private final LongOpenHashSet visited = new LongOpenHashSet();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    int matched;
    int added;

    ConnectedScan(ServerLevel level, BlockPos start, Block target) {
        this.dimension = level.dimension();
        this.target = target;
        frontier.enqueue(start.asLong());
        visited.add(start.asLong());
    }

    static Block loadedBlock(ServerLevel level, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos)) return null;
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return null;
        var state = chunk.getBlockState(pos);
        return state.isAir() ? null : state.getBlock();
    }

    // Charge the budget even for blocks removed or unloaded since their discovery.
    long[] advance(ServerLevel level, Set<BlockPos> selection) {
        LongArrayList delta = new LongArrayList();
        for (int i = 0; i < SLICE && !finished(); i++) {
            long packed = frontier.dequeueLong();
            cursor.set(packed);
            if (loadedBlock(level, cursor) != target) continue;
            matched++;
            if (selection.add(cursor.immutable())) {
                delta.add(packed);
                added++;
            }
            int x = cursor.getX(), y = cursor.getY(), z = cursor.getZ();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        cursor.set(x + dx, y + dy, z + dz);
                        long next = cursor.asLong();
                        if (visited.add(next) && loadedBlock(level, cursor) == target) {
                            frontier.enqueue(next);
                        }
                    }
                }
            }
        }
        return delta.toLongArray();
    }

    boolean finished() {
        return frontier.isEmpty() || matched >= MultiblockSelection.MAX_CONNECTED_BLOCKS;
    }

    boolean truncated() {
        return matched == MultiblockSelection.MAX_CONNECTED_BLOCKS && !frontier.isEmpty();
    }
}
