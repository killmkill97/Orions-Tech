package dev.spacedcore.rocket;

import dev.spacedcore.registry.NFContent;
import dev.spacedcore.block.entity.GuidanceComputerBlockEntity;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;

public final class RocketStructure {
    public static final int MAX_PAD_BLOCKS = 4096;
    public static final int MAX_VOLUME = 262_144;
    public static final int MAX_ROCKET_BLOCKS = 8192;

    public enum Status {
        READY, NO_PAD, INVALID_PAD, NO_FRAME, TOO_LARGE, UNLOADED,
        NO_ENGINE, NO_COMPUTER, NO_TANK, DISCONNECTED, ASSEMBLED, OCCUPIED, FAILED, NO_STATION, MIXED_ENGINES
    }

    public record Pad(int minX, int maxX, int y, int minZ, int maxZ) {
        public boolean contains(int x, int z) {
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }
        public AABB bounds(int height) {
            return new AABB(minX, y + 1, minZ, maxX + 1, y + 1 + height, maxZ + 1);
        }
        public BlockPos origin() { return new BlockPos(minX, y + 1, minZ); }

        /**
         * The single block used as the station's landing reference.  It is the
         * middle launch-pad block (lower middle for an even-sized pad), at the
         * pad's surface Y rather than the assembler or rocket origin.
         */
        public BlockPos center() {
            return new BlockPos(
                    minX + (maxX - minX) / 2,
                    y,
                    minZ + (maxZ - minZ) / 2
            );
        }
    }

    public record Part(BlockPos pos, BlockState state, CompoundTag blockEntityData) {
        public CompoundTag save(boolean includeBlockEntity) {
            CompoundTag tag = new CompoundTag();
            tag.putLong("Pos", pos.asLong());
            tag.put("State", NbtUtils.writeBlockState(state));
            // The moving renderer needs tank contents and fuel-tank camo to draw the virtual rocket.
            // Other block entity state stays server-side until a full save/disassembly.
            if ((includeBlockEntity
                    || state.is(NFContent.FLUID_TANK.get())
                    || NFContent.isRocketTank(state))
                    && !blockEntityData.isEmpty()) {
                tag.put("BlockEntity", blockEntityData.copy());
            }
            return tag;
        }
    }

    public record Scan(Status status, Pad pad, int height, List<Part> parts, int engines, int computers, int tanks,
                       int seats, int flightId, int oxidizerTanks) {
        public Scan(Status status, Pad pad, int height, List<Part> parts, int engines, int computers, int tanks, int seats, int flightId) {
            this(status, pad, height, parts, engines, computers, tanks, seats, flightId, 0);
        }
        public Scan(Status status, Pad pad, int height, List<Part> parts, int engines, int computers, int tanks, int seats) {
            this(status, pad, height, parts, engines, computers, tanks, seats, 0);
        }
    }
    public record PadResult(Status status, Pad pad) {}

    private RocketStructure() {}

    public static boolean infrastructure(BlockState state) {
        return state.is(NFContent.LAUNCH_PAD.get()) || state.is(NFContent.SPACE_STRUCTURE_BLOCK.get())
                || state.getBlock() instanceof RocketFacilityBlock
                || state.is(NFContent.ROCKET_ITEM_LOADER.get()) || state.is(NFContent.S_NET_WIRE.get())
                || state.is(NFContent.SNET_HATCH.get()) || state.getBlock() instanceof dev.spacedcore.snet.MissionStationBlock;
    }

    public static PadResult findPad(Level level, BlockPos facility, boolean allowOnPad) {
        return findPad(facility, allowOnPad, pos -> level.hasChunkAt(pos) ? level.getBlockState(pos) : null);
    }

    /** Launch only. Read saved blocks without generating terrain or keeping a remote station ticking. */
    public static PadResult findStationPad(ServerLevel level, BlockPos assembler) {
        Map<Long, ChunkAccess> chunks = new LinkedHashMap<>();
        Function<BlockPos, BlockState> read = pos -> {
            if (!level.isInWorldBounds(pos)) return null;
            int x = pos.getX() >> 4, z = pos.getZ() >> 4;
            // EMPTY reads the existing chunk with a short-lived vanilla ticket, even across pad edges.
            var chunk = chunks.computeIfAbsent(ChunkPos.asLong(x, z),
                    key -> level.getChunk(x, z, ChunkStatus.EMPTY, true));
            return chunk == null ? null : chunk.getBlockState(pos);
        };
        var station = read.apply(assembler);
        if (station == null) return new PadResult(Status.UNLOADED, null);
        if (!station.is(NFContent.ROCKET_ASSEMBLER.get())) return new PadResult(Status.NO_STATION, null);
        return findPad(assembler, false, read);
    }

    private static PadResult findPad(BlockPos facility, boolean allowOnPad, Function<BlockPos, BlockState> read) {
        BlockPos start = null;
        if (allowOnPad) {
            var below = read.apply(facility.below());
            if (below != null && below.is(NFContent.LAUNCH_PAD.get())) start = facility.below();
        }
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (start != null) break;
            var next = facility.relative(side);
            var state = read.apply(next);
            if (state == null) return new PadResult(Status.UNLOADED, null);
            if (state.is(NFContent.LAUNCH_PAD.get())) start = next;
        }
        if (start == null) return new PadResult(Status.NO_PAD, null);
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        seen.add(start);
        queue.add(start);
        int minX = start.getX(), maxX = minX, minZ = start.getZ(), maxZ = minZ;
        while (!queue.isEmpty()) {
            BlockPos pos = queue.removeFirst();
            minX = Math.min(minX, pos.getX()); maxX = Math.max(maxX, pos.getX());
            minZ = Math.min(minZ, pos.getZ()); maxZ = Math.max(maxZ, pos.getZ());
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos next = pos.relative(side);
                if (seen.contains(next)) continue;
                var state = read.apply(next);
                if (state == null) return new PadResult(Status.UNLOADED, null);
                if (state.is(NFContent.LAUNCH_PAD.get())) {
                    seen.add(next);
                    if (seen.size() > MAX_PAD_BLOCKS) return new PadResult(Status.TOO_LARGE, null);
                    queue.add(next);
                }
            }
        }
        Pad pad = new Pad(minX, maxX, start.getY(), minZ, maxZ);
        if (maxX - minX < 2 || maxZ - minZ < 2 || (long) (maxX - minX + 1) * (maxZ - minZ + 1) != seen.size()) {
            return new PadResult(Status.INVALID_PAD, null);
        }
        return new PadResult(Status.READY, pad);
    }

    public static RocketEntity findDockedRocket(ServerLevel level, BlockPos loader) {
        PadResult result = findPad(level, loader, true);
        if (result.pad() == null) return null;
        for (RocketEntity rocket : level.getEntitiesOfClass(RocketEntity.class, result.pad().bounds(level.getHeight()))) {
            if ((rocket.phase() == RocketFlight.Phase.READY || rocket.phase() == RocketFlight.Phase.LANDED)
                    && rocket.dockedAt(result.pad())) return rocket;
        }
        return null;
    }

    private static Direction sideOf(Pad pad, BlockPos pos) {
        if (pos.getX() < pad.minX) return Direction.WEST;
        if (pos.getX() > pad.maxX) return Direction.EAST;
        if (pos.getZ() < pad.minZ) return Direction.NORTH;
        return Direction.SOUTH;
    }

    // Orbital flights stay above the launch pad at Y=480 even while hidden.
    public static RocketEntity orbitalFlight(ServerLevel level, Pad pad) {
        var area = pad.bounds(Math.max(768, level.getMaxBuildHeight() + 256) - pad.y());
        for (var rocket : level.getEntitiesOfClass(RocketEntity.class, area)) {
            if (rocket.returningTo(pad)) return rocket;
        }
        return null;
    }

    public static Scan scan(ServerLevel level, BlockPos assembler) {
        PadResult result = findPad(level, assembler, false);
        if (result.pad == null) return empty(result.status, null, 0);
        Pad pad = result.pad;
        RocketEntity flight = orbitalFlight(level, pad);
        if (flight != null) {
            return new Scan(Status.OCCUPIED, pad, 0, List.of(), 0, 0, 0, 0, flight.getId());
        }
        int height = 0;
        Direction assemblerSide = sideOf(pad, assembler);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (side == assemblerSide) continue;
            int count = side.getAxis() == Direction.Axis.X ? pad.maxZ - pad.minZ + 1 : pad.maxX - pad.minX + 1;
            for (int i = 0; i < count; i++) {
                BlockPos base = switch (side) {
                    case WEST -> new BlockPos(pad.minX - 1, pad.y, pad.minZ + i);
                    case EAST -> new BlockPos(pad.maxX + 1, pad.y, pad.minZ + i);
                    case NORTH -> new BlockPos(pad.minX + i, pad.y, pad.minZ - 1);
                    default -> new BlockPos(pad.minX + i, pad.y, pad.maxZ + 1);
                };
                int column = 0;
                while (base.getY() + column < level.getMaxBuildHeight()
                        && level.getBlockState(base.above(column)).is(NFContent.SPACE_STRUCTURE_BLOCK.get())) column++;
                height = Math.max(height, column);
            }
        }
        if (height == 0) return empty(Status.NO_FRAME, pad, 0);
        if (pad.y + height >= level.getMaxBuildHeight()
                || (long) (pad.maxX - pad.minX + 1) * (pad.maxZ - pad.minZ + 1) * height > MAX_VOLUME) {
            return empty(Status.TOO_LARGE, pad, height);
        }
        var occupants = level.getEntitiesOfClass(RocketEntity.class, pad.bounds(height));
        if (!occupants.isEmpty()) {
            for (var rocket : occupants) {
                if (rocket.dockedAt(pad)) {
                    return new Scan(Status.OCCUPIED, pad, height, List.of(), 0, 0, 0, 0, rocket.getId());
                }
            }
            return empty(Status.OCCUPIED, pad, height);
        }
        Map<BlockPos, Part> parts = new LinkedHashMap<>();
        int engines = 0, computers = 0, tanks = 0, oxidizerTanks = 0, seats = 0;
        BlockPos engine = null;
        Block engineType = null;
        boolean mixedEngines = false;
        for (BlockPos cursor : BlockPos.betweenClosed(pad.minX, pad.y + 1, pad.minZ, pad.maxX, pad.y + height, pad.maxZ)) {
            if (!level.hasChunkAt(cursor)) return empty(Status.UNLOADED, pad, height);
            BlockState state = level.getBlockState(cursor);
            if (state.isAir() || infrastructure(state)) continue;
            BlockPos relative = cursor.subtract(pad.origin()).immutable();
            BlockEntity blockEntity = level.getBlockEntity(cursor);
            parts.put(relative, new Part(relative, state, blockEntity == null ? new CompoundTag() : blockEntity.saveWithFullMetadata(level.registryAccess())));
            if (parts.size() > MAX_ROCKET_BLOCKS) return empty(Status.TOO_LARGE, pad, height);
            if (NFContent.isRocketEngine(state)) {
                engines++;
                if (engineType == null) engineType = state.getBlock();
                else if (!state.is(engineType)) mixedEngines = true;
                engine = relative;
            }
            if (state.is(NFContent.GUIDANCE_COMPUTER.get())) computers++;
            if (state.is(NFContent.ROCKET_OXIDIZER_TANK.get())) oxidizerTanks++;
            else if (NFContent.isRocketTank(state)) tanks++;
            if (state.is(NFContent.ROCKET_SEAT.get())) seats++;
        }
        Status status = engines == 0 ? Status.NO_ENGINE : computers == 0 ? Status.NO_COMPUTER : tanks == 0 ? Status.NO_TANK : Status.READY;
        if (engine != null && !connected(parts.keySet(), engine)) status = Status.DISCONNECTED;
        if (mixedEngines) status = Status.MIXED_ENGINES;
        return new Scan(status, pad, height, List.copyOf(parts.values()), engines, computers, tanks, seats, 0, oxidizerTanks);
    }

    public static boolean connected(Set<BlockPos> positions, BlockPos start) {
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        visited.add(start); queue.add(start);
        while (!queue.isEmpty()) {
            for (Direction direction : Direction.values()) {
                BlockPos next = queue.peekFirst().relative(direction);
                if (positions.contains(next) && visited.add(next)) queue.addLast(next);
            }
            queue.removeFirst();
        }
        return visited.size() == positions.size();
    }

    private static Scan empty(Status status, Pad pad, int height) {
        return new Scan(status, pad, height, List.of(), 0, 0, 0, 0);
    }

    public static RocketEntity assemble(ServerLevel level, Scan scan) {
        if (scan.status != Status.READY || orbitalFlight(level, scan.pad) != null) return null;
        RocketEntity rocket = new RocketEntity(NFContent.ROCKET_ENTITY.get(), level);
        rocket.initialize(scan);
        List<Part> removed = new ArrayList<>();
        try {
            // Detach block entities before replacing blocks so inventories are not also dropped into the world.
            for (Part part : scan.parts) {
                BlockPos pos = scan.pad.origin().offset(part.pos);
                removed.add(part);
                level.removeBlockEntity(pos);
                if (!level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS)) {
                    throw new IllegalStateException("Unable to remove rocket block");
                }
            }
            if (!level.addFreshEntity(rocket)) throw new IllegalStateException("Unable to spawn rocket");
        } catch (RuntimeException exception) {
            rocket.discard();
            for (Part part : removed) {
                BlockPos pos = scan.pad.origin().offset(part.pos);
                level.setBlock(pos, part.state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                if (!part.blockEntityData.isEmpty()) {
                    BlockEntity restored = BlockEntity.loadStatic(pos, part.state, part.blockEntityData, level.registryAccess());
                    if (restored != null) level.setBlockEntity(restored);
                }
            }
            dev.spacedcore.SpacedCore.LOGGER.error("Rocket assembly rolled back", exception);
            return null;
        }
        for (Part part : scan.parts) level.updateNeighborsAt(scan.pad.origin().offset(part.pos), part.state.getBlock());
        return rocket;
    }

    public static boolean disassemble(ServerLevel level, RocketEntity rocket) {
        if (rocket.level() != level || !rocket.canDisassemble()) return false;
        BlockPos origin = rocket.blockPosition();
        List<BlockPos> targets = new ArrayList<>(rocket.parts().size());
        for (Part part : rocket.parts()) {
            BlockPos target = origin.offset(part.pos());
            if (target.getY() < level.getMinBuildHeight() || target.getY() >= level.getMaxBuildHeight()
                    || !level.hasChunkAt(target) || !level.getBlockState(target).isAir()) return false;
            targets.add(target);
        }

        List<BlockPos> placed = new ArrayList<>(targets.size());
        try {
            for (int i = 0; i < rocket.parts().size(); i++) {
                Part part = rocket.parts().get(i);
                BlockPos target = targets.get(i);
                if (!level.setBlock(target, part.state(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) {
                    throw new IllegalStateException("Unable to place rocket block");
                }
                if (!part.blockEntityData.isEmpty()) {
                    BlockEntity restored = BlockEntity.loadStatic(target, part.state(), part.blockEntityData, level.registryAccess());
                    if (restored != null) level.setBlockEntity(restored);
                }
                placed.add(target);
            }
        } catch (RuntimeException exception) {
            for (BlockPos target : placed) {
                level.removeBlockEntity(target);
                level.setBlock(target, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
            }
            dev.spacedcore.SpacedCore.LOGGER.error("Rocket disassembly rolled back", exception);
            return false;
        }
        for (BlockPos target : placed) level.updateNeighborsAt(target, level.getBlockState(target).getBlock());
        for (int i = 0; i < rocket.parts().size(); i++) {
            Part part = rocket.parts().get(i);
            if (!part.state().is(NFContent.GUIDANCE_COMPUTER.get())) continue;
            BlockEntity blockEntity = level.getBlockEntity(targets.get(i));
            if (blockEntity instanceof GuidanceComputerBlockEntity guidanceComputer) {
                guidanceComputer.setItem(0, rocket.linker());
            }
        }
        // Dismantling a parked vehicle is not a flight loss.
        rocket.ejectPassengers();
        rocket.discard();
        return true;
    }
}
