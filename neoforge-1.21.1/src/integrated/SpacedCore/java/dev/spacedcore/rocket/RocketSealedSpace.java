package dev.spacedcore.rocket;

import dev.spacedcore.block.entity.RocketFuelTankBlockEntity;
import dev.spacedcore.registry.NFContent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Finds air volumes sealed by a rocket's casing/glass shell.  The search is
 * performed against the assembled part map because the blocks are removed from
 * the world while the rocket entity is active.
 */
public final class RocketSealedSpace {
    private static final long MAX_SCAN_VOLUME = 1_000_000L;

    private RocketSealedSpace() {
    }

    public static Result find(List<RocketStructure.Part> parts) {
        return find(parts, null);
    }

    public static Result find(List<RocketStructure.Part> parts, HolderLookup<Block> blocksRegistry) {
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        List<BlockPos> seats = new ArrayList<>();
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        boolean hasShell = false;
        for (RocketStructure.Part part : parts) {
            BlockPos pos = part.pos().immutable();
            BlockState displayedState = displayedState(part, blocksRegistry);
            blocks.put(pos, displayedState);
            if (part.state().is(NFContent.ROCKET_SEAT.get())) {
                seats.add(pos);
            }
            if (!isShell(displayedState)) {
                continue;
            }
            hasShell = true;
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }
        if (!hasShell || seats.isEmpty()) {
            return Result.EMPTY;
        }

        long width = (long) maxX - minX + 3L;
        long height = (long) maxY - minY + 3L;
        long depth = (long) maxZ - minZ + 3L;
        if (width <= 0L || height <= 0L || depth <= 0L || width * height * depth > MAX_SCAN_VOLUME) {
            return Result.EMPTY;
        }

        BlockPos scanMin = new BlockPos(minX - 1, minY - 1, minZ - 1);
        BlockPos scanMax = new BlockPos(maxX + 1, maxY + 1, maxZ + 1);
        Set<BlockPos> outside = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (int x = scanMin.getX(); x <= scanMax.getX(); x++) {
            for (int y = scanMin.getY(); y <= scanMax.getY(); y++) {
                enqueueIfOpen(new BlockPos(x, y, scanMin.getZ()), outside, queue, blocks);
                enqueueIfOpen(new BlockPos(x, y, scanMax.getZ()), outside, queue, blocks);
            }
        }
        for (int x = scanMin.getX(); x <= scanMax.getX(); x++) {
            for (int z = scanMin.getZ(); z <= scanMax.getZ(); z++) {
                enqueueIfOpen(new BlockPos(x, scanMin.getY(), z), outside, queue, blocks);
                enqueueIfOpen(new BlockPos(x, scanMax.getY(), z), outside, queue, blocks);
            }
        }
        for (int y = scanMin.getY(); y <= scanMax.getY(); y++) {
            for (int z = scanMin.getZ(); z <= scanMax.getZ(); z++) {
                enqueueIfOpen(new BlockPos(scanMin.getX(), y, z), outside, queue, blocks);
                enqueueIfOpen(new BlockPos(scanMax.getX(), y, z), outside, queue, blocks);
            }
        }
        flood(queue, outside, blocks, scanMin, scanMax);

        Set<BlockPos> inspected = new HashSet<>();
        Set<BlockPos> protectedSeats = new HashSet<>();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BlockPos start = new BlockPos(x, y, z);
                    if (isBarrier(start, blocks)
                            || outside.contains(start)
                            || !inspected.add(start)) {
                        continue;
                    }
                    Set<BlockPos> component = new HashSet<>();
                    queue.clear();
                    queue.add(start);
                    boolean containsSeat = false;
                    int shellMinX = Integer.MAX_VALUE, shellMinY = Integer.MAX_VALUE, shellMinZ = Integer.MAX_VALUE;
                    int shellMaxX = Integer.MIN_VALUE, shellMaxY = Integer.MIN_VALUE, shellMaxZ = Integer.MIN_VALUE;
                    while (!queue.isEmpty()) {
                        BlockPos current = queue.removeFirst();
                        if (!component.add(current)) {
                            continue;
                        }
                        if (seats.contains(current)) {
                            containsSeat = true;
                        }
                        for (Direction direction : Direction.values()) {
                            BlockPos next = current.relative(direction);
                            BlockState nextState = blocks.get(next);
                            if (isShell(nextState)) {
                                shellMinX = Math.min(shellMinX, next.getX());
                                shellMinY = Math.min(shellMinY, next.getY());
                                shellMinZ = Math.min(shellMinZ, next.getZ());
                                shellMaxX = Math.max(shellMaxX, next.getX());
                                shellMaxY = Math.max(shellMaxY, next.getY());
                                shellMaxZ = Math.max(shellMaxZ, next.getZ());
                                continue;
                            }
                            if (next.getX() < minX || next.getX() > maxX
                                    || next.getY() < minY || next.getY() > maxY
                                    || next.getZ() < minZ || next.getZ() > maxZ
                                    || outside.contains(next)
                                    || isBarrier(next, blocks)
                                    || inspected.contains(next)) {
                                continue;
                            }
                            inspected.add(next);
                            queue.addLast(next);
                        }
                    }
                    boolean completeCorners = shellMinX != Integer.MAX_VALUE
                            && hasAllCorners(blocks, shellMinX, shellMinY, shellMinZ, shellMaxX, shellMaxY, shellMaxZ);
                    if (containsSeat && completeCorners) {
                        for (BlockPos seat : seats) {
                            if (component.contains(seat)) {
                                protectedSeats.add(seat);
                            }
                        }
                    }
                }
            }
        }
        return protectedSeats.isEmpty() ? Result.EMPTY : new Result(protectedSeats);
    }

    /**
     * A compartment must have all eight corners represented by a solid shell
     * block.  This is checked separately from the air flood fill so that an
     * otherwise closed room cannot be considered sealed with missing corners.
     */
    private static boolean hasAllCorners(
            Map<BlockPos, BlockState> blocks,
            int minX,
            int minY,
            int minZ,
            int maxX,
            int maxY,
            int maxZ
    ) {
        for (int x : new int[]{minX, maxX}) {
            for (int y : new int[]{minY, maxY}) {
                for (int z : new int[]{minZ, maxZ}) {
                    if (!isCornerBarrier(blocks.get(new BlockPos(x, y, z)))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static void flood(
            ArrayDeque<BlockPos> queue,
            Set<BlockPos> outside,
            Map<BlockPos, BlockState> blocks,
            BlockPos min,
            BlockPos max
    ) {
        while (!queue.isEmpty()) {
            BlockPos current = queue.removeFirst();
            for (Direction direction : Direction.values()) {
                BlockPos next = current.relative(direction);
                if (next.getX() < min.getX() || next.getX() > max.getX()
                        || next.getY() < min.getY() || next.getY() > max.getY()
                        || next.getZ() < min.getZ() || next.getZ() > max.getZ()
                        || isBarrier(next, blocks)
                        || !outside.add(next)) {
                    continue;
                }
                queue.addLast(next);
            }
        }
    }

    private static void enqueueIfOpen(
            BlockPos pos,
            Set<BlockPos> outside,
            ArrayDeque<BlockPos> queue,
            Map<BlockPos, BlockState> blocks
    ) {
        if (!isBarrier(pos, blocks)
                && outside.add(pos)) {
            queue.addLast(pos);
        }
    }

    private static boolean isBarrier(
            BlockPos pos,
            Map<BlockPos, BlockState> blocks
    ) {
        BlockState state = blocks.get(pos);
        // All registered enclosure blocks stop the flood fill.  Corner
        // validity is checked against the shell surrounding each seat
        // component, rather than against unrelated rocket attachments.
        return isShell(state);
    }

    private static boolean isCornerBarrier(BlockState state) {
        return isShell(state) && !state.is(NFContent.SPACE_GLASS.get());
    }

    /** Blocks that can occupy a rocket enclosure's boundary. */
    private static boolean isShell(BlockState state) {
        return state != null
                && (state.is(NFContent.SPACE_CASING.get())
                || state.is(NFContent.SPACE_GLASS.get())
                || state.is(NFContent.ROCKET_CARGO_BAY.get())
                || state.is(NFContent.FLUID_TANK.get()));
    }

    private static BlockState displayedState(RocketStructure.Part part, HolderLookup<Block> blocksRegistry) {
        if (blocksRegistry != null && part.state().is(NFContent.ROCKET_FUEL_TANK.get())) {
            return RocketFuelTankBlockEntity.readDisplayedState(part.state(), part.blockEntityData(), blocksRegistry);
        }
        return part.state();
    }

    public record Result(Set<BlockPos> protectedSeats) {
        private static final Result EMPTY = new Result(Set.of());

        public Result {
            protectedSeats = Set.copyOf(protectedSeats);
        }

        public boolean hasProtectedSeat() {
            return !protectedSeats.isEmpty();
        }
    }
}
