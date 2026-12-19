package dev.oriontech.neoforge.substation;

import dev.kmutliblock.block.EnergyInputHatchBlock;
import dev.kmutliblock.block.EnergyOutputHatchBlock;
import dev.kmutliblock.block.MachinePartStateProperties;
import dev.kmutliblock.registry.ApiContent;
import dev.kmutliblock.voltage.NFVoltageTier;
import dev.oriontech.neoforge.substation.block.SubstationBatteryBlock;
import dev.oriontech.neoforge.substation.block.SubstationControllerBlock;
import dev.gridengineering.config.BatteryConfig;
import dev.oriontech.neoforge.laser.LaserPorts;
import net.minecraft.world.level.chunk.LevelChunk;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class SubstationStructure {
    public static final int MAX_SIZE = 11;
    public static final int MIN_TRANSFORMER_CASINGS = 8;

    private SubstationStructure() {}

    public enum ShellPart {
        CASING, PANEL, INPUT, OUTPUT, CONTROL, INVALID;

        public boolean fits(boolean frame) {
            return this == CONTROL || this == INPUT || this == OUTPUT || this == (frame ? CASING : PANEL);
        }
    }

    public static ShellPart shellPart(BlockState state) {
        if (state.getBlock() instanceof dev.oriontech.neoforge.redstone.ControlHatch) return ShellPart.CONTROL;
        if (state.is(Substation.CASING.get())) return ShellPart.CASING;
        if (state.getBlock() instanceof LaserPorts.Optical) return ShellPart.INVALID;
        if (state.getBlock() instanceof EnergyInputHatchBlock) return ShellPart.INPUT;
        if (state.getBlock() instanceof EnergyOutputHatchBlock) return ShellPart.OUTPUT;
        if (state.is(Substation.GLASS.get()) || state.is(Substation.COOLING_FAN.get())
                || state.is(Substation.FLUID_COOLANT_PORT.get()) || state.is(Substation.CHEMICAL_COOLANT_PORT.get()))
            return ShellPart.PANEL;
        return ShellPart.INVALID;
    }

    // This edge lies strictly inside any larger candidate, whose interior cannot contain a frame part.
    public static BlockPos sizeMarker(BlockPos controller, Direction front, int size) {
        return controller.relative(front.getOpposite(), size - 1).above(size - 1);
    }

    public record Result(int size, long capacity, int batteries, int fuses,
                         List<BlockPos> inputs, List<BlockPos> outputs, List<BlockPos> controls) {
        public static final Result INCOMPLETE = new Result(0, 0, 0, 0, List.of(), List.of(), List.of());
    }

    private record Stamp(int x, int z, LevelChunk chunk, long revision) {
        boolean current(ServerLevel level) {
            if (chunk == null) return !level.hasChunk(x, z) && level.getChunkSource().getChunkNow(x, z) == null;
            return level.getChunkSource().getChunkNow(x, z) == chunk
                    && ((SubstationChunkRevision)chunk).orionstech$blockRevision() == revision;
        }
    }

    public static final class Cache {
        private static final Stamp[] NO_STAMPS = new Stamp[0];
        private Stamp[] stamps = NO_STAMPS;
        private Result result = Result.INCOMPLETE;
        private Direction facing;
        private long multiplier;
        private final boolean transformer;

        public Cache() { this(false); }
        public Cache(boolean transformer) { this.transformer = transformer; }

        public Result get(ServerLevel level, BlockPos pos, Direction front) {
            long setting = transformer ? 0 : BatteryConfig.capacityVoltageMultiplier();
            if (facing == front && setting == multiplier && stamps.length != 0) {
                boolean valid = true;
                for (Stamp stamp : stamps) if (!stamp.current(level)) { valid = false; break; }
                if (valid) return result;
            }
            facing = front;
            multiplier = setting;
            result = transformer ? scanTransformer(level, pos, front) : scan(level, pos, front);
            stamps = NO_STAMPS;
            // A repair or chunk load anywhere in the largest candidate cube can complete a failed scan.
            int size = transformer ? 3 : result.size() == 0 ? MAX_SIZE : result.size();
            Cube cube = new Cube(pos, front, size);
            BlockPos a = cube.at(0, 0, 0), b = cube.at(size - 1, 0, size - 1);
            List<Stamp> loaded = new ArrayList<>(4);
            for (int x = Math.min(a.getX(), b.getX()) >> 4; x <= Math.max(a.getX(), b.getX()) >> 4; x++) {
                for (int z = Math.min(a.getZ(), b.getZ()) >> 4; z <= Math.max(a.getZ(), b.getZ()) >> 4; z++) {
                    LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                    if (chunk == null) {
                        if (result.size() != 0 || level.hasChunk(x, z)) return result = Result.INCOMPLETE;
                        loaded.add(new Stamp(x, z, null, 0));
                    } else {
                        loaded.add(new Stamp(x, z, chunk, ((SubstationChunkRevision)chunk).orionstech$blockRevision()));
                    }
                }
            }
            stamps = loaded.toArray(Stamp[]::new);
            return result;
        }
    }

    private record Cube(BlockPos controller, Direction front, int size) {
        BlockPos at(int x, int y, int z) {
            return controller.relative(front.getClockWise(), x - size / 2)
                    .relative(front.getOpposite(), z).above(y);
        }

        boolean loaded(ServerLevel level) {
            BlockPos first = at(0, 0, 0), last = at(size - 1, size - 1, size - 1);
            return !level.isOutsideBuildHeight(first) && !level.isOutsideBuildHeight(last)
                    && level.hasChunksAt(BlockPos.min(first, last), BlockPos.max(first, last));
        }

    }

    private static int boundaries(int size, int x, int y, int z) {
        return boundary(size, x) + boundary(size, y) + boundary(size, z);
    }

    private static int boundary(int size, int coordinate) { return coordinate == 0 || coordinate == size - 1 ? 1 : 0; }

    public static Result scan(ServerLevel level, BlockPos controller, Direction front) {
        BlockState state = level.getBlockState(controller);
        if (!state.is(Substation.CONTROLLER.get()) || state.getValue(SubstationControllerBlock.FACING) != front)
            return Result.INCOMPLETE;
        for (int size = 5; size <= MAX_SIZE; size += 2) {
            Cube cube = new Cube(controller, front, size);
            BlockPos edge = sizeMarker(controller, front, size);
            if (level.isOutsideBuildHeight(edge) || !level.hasChunkAt(edge)) return Result.INCOMPLETE;
            if (!shellPart(level.getBlockState(edge)).fits(true)) continue;
            if (!cube.loaded(level)) return Result.INCOMPLETE;
            return inspect(level, cube);
        }
        return Result.INCOMPLETE;
    }

    private static Result inspect(ServerLevel level, Cube cube) {
        int size = cube.size;
        int batteries = 0, fuses = 0;
        long capacity = 0;
        List<BlockPos> inputs = new ArrayList<>(), outputs = new ArrayList<>(), controls = new ArrayList<>();
        BlockPos origin = cube.at(0, 0, 0);
        Direction right = cube.front.getClockWise(), inward = cube.front.getOpposite();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int z = 0; z < size; z++) {
            for (int y = 0; y < size; y++) {
                pos.set(origin).move(inward, z).move(Direction.UP, y);
                for (int x = 0; x < size; x++, pos.move(right)) {
                    if (pos.equals(cube.controller)) continue;
                    BlockState state = level.getBlockState(pos);
                    int boundaries = boundaries(cube.size, x, y, z);
                    switch (boundaries) {
                        case 0 -> {
                            if (state.getBlock() instanceof SubstationBatteryBlock battery) {
                                batteries++;
                                capacity += Math.min(Long.MAX_VALUE - capacity, battery.capacity());
                            } else if (state.is(Substation.FUSE.get())) fuses++;
                            else if (!state.isAir()) return Result.INCOMPLETE;
                        }
                        default -> {
                            ShellPart part = shellPart(state);
                            if (!part.fits(boundaries >= 2)) return Result.INCOMPLETE;
                            if (part == ShellPart.INPUT) inputs.add(pos.immutable());
                            else if (part == ShellPart.OUTPUT) outputs.add(pos.immutable());
                            else if (part == ShellPart.CONTROL) controls.add(pos.immutable());
                        }
                    }
                }
            }
        }
        return new Result(size, capacity, batteries, fuses, List.copyOf(inputs), List.copyOf(outputs), List.copyOf(controls));
    }

    private static Result scanTransformer(ServerLevel level, BlockPos controller, Direction front) {
        Cube cube = new Cube(controller.below(), front, 3);
        if (!cube.loaded(level)) return Result.INCOMPLETE;
        BlockState state = level.getBlockState(controller);
        if (!state.is(Substation.ACTIVE_TRANSFORMER.get()) || state.getValue(SubstationControllerBlock.FACING) != front)
            return Result.INCOMPLETE;
        int casings = 0;
        List<BlockPos> inputs = new ArrayList<>(), outputs = new ArrayList<>(), controls = new ArrayList<>();
        for (int z = 0; z < 3; z++) for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++) {
            BlockPos pos = cube.at(x, y, z);
            if (pos.equals(controller)) continue;
            BlockState part = level.getBlockState(pos);
            if (x == 1 && y == 1 && z == 1) {
                if (!part.is(Substation.MANAGEMENT_UNIT.get())) return Result.INCOMPLETE;
            } else if (part.is(Substation.HIGH_CURRENT_CASING.get())) casings++;
            else if (part.getBlock() instanceof EnergyInputHatchBlock) inputs.add(pos);
            else if (part.getBlock() instanceof EnergyOutputHatchBlock) outputs.add(pos);
            else if (part.getBlock() instanceof dev.oriontech.neoforge.redstone.ControlHatch) controls.add(pos.immutable());
            else return Result.INCOMPLETE;
        }
        return casings < MIN_TRANSFORMER_CASINGS ? Result.INCOMPLETE : new Result(3, 0, 0, 0, List.copyOf(inputs), List.copyOf(outputs), List.copyOf(controls));
    }

    public static BlockState starterBlock(int size, int x, int y, int z, Direction front) {
        int center = size / 2;
        if (size == 3) return x == 1 && y == 1 && z == 1 ? Substation.MANAGEMENT_UNIT.get().defaultBlockState()
                : Substation.HIGH_CURRENT_CASING.get().defaultBlockState();
        if (z == 0 && y == 1 && Math.abs(x - center) == 1)
            return (x < center ? ApiContent.energyInputHatch(NFVoltageTier.LV).get()
                    : ApiContent.energyOutputHatch(NFVoltageTier.LV).get()).defaultBlockState()
                    .setValue(MachinePartStateProperties.FACING, front);
        return switch (boundaries(size, x, y, z)) {
            case 0 -> x == center && y == center && z == center ? Substation.lvBattery().defaultBlockState() : Blocks.AIR.defaultBlockState();
            case 1 -> Substation.GLASS.get().defaultBlockState();
            default -> Substation.CASING.get().defaultBlockState();
        };
    }

    public static boolean buildStarter(ServerLevel level, BlockPos controller) {
        BlockState state = level.getBlockState(controller);
        if (!(state.getBlock() instanceof SubstationControllerBlock)) return false;
        if (state.is(Substation.ACTIVE_TRANSFORMER.get())) {
            Cube cube = new Cube(controller.below(), state.getValue(SubstationControllerBlock.FACING), 3);
            if (!cube.loaded(level)) return false;
            for (int z = 0; z < 3; z++) for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++) {
                BlockPos pos = cube.at(x, y, z);
                if (pos.equals(controller)) continue;
                BlockState target = starterBlock(3, x, y, z, cube.front);
                if (level.getBlockState(pos) != target) level.setBlockAndUpdate(pos, target);
            }
            return true;
        }
        Cube cube = new Cube(controller, state.getValue(SubstationControllerBlock.FACING), 5);
        if (!cube.loaded(level)) return false;
        for (int z = 0; z < 5; z++) for (int y = 0; y < 5; y++) for (int x = 0; x < 5; x++) {
            BlockPos pos = cube.at(x, y, z);
            if (pos.equals(controller)) continue;
            BlockState target = starterBlock(5, x, y, z, cube.front);
            if (level.getBlockState(pos) != target) level.setBlockAndUpdate(pos, target);
        }
        return true;
    }
}
