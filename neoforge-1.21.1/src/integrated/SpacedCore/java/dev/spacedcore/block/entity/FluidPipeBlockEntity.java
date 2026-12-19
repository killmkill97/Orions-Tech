package dev.spacedcore.block.entity;

import dev.spacedcore.block.FluidPipeBlock;
import dev.spacedcore.block.PipeConnectionMode;
import dev.spacedcore.registry.NFContent;
import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

/**
 * Storage-free fluid pipe executor.
 *
 * <p>The pipe does not buffer fluid. Once per tick, the lexicographically first pipe in a connected
 * network scans adjacent fluid handlers, drains from handlers that can provide fluid, and fills handlers
 * that can accept it. Destination choice uses a small power-of-two-choices pass to avoid filling one
 * target completely before touching the next.</p>
 */
public final class FluidPipeBlockEntity extends BlockEntity {
    private static final int MAX_NETWORK_PIPES = 2_048;
    private static final String CONNECTIONS_TAG = "Connections";
    private final EnumMap<Direction, PipeConnectionMode> connectionModes = new EnumMap<>(Direction.class);

    public FluidPipeBlockEntity(BlockPos pos, BlockState state) {
        super(NFContent.FLUID_PIPE_BLOCK_ENTITY.get(), pos, state);
        for (Direction direction : Direction.values()) {
            this.connectionModes.put(direction, PipeConnectionMode.CONNECTED);
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, FluidPipeBlockEntity pipe) {
        pipe.serverTick(level, pos);
    }

    private void serverTick(Level level, BlockPos pos) {
        PipeNetwork network = scanNetwork(level, pos);
        if (!pos.equals(network.leader())) {
            return;
        }
        List<Endpoint> endpoints = collectEndpoints(level, network.pipes());
        if (endpoints.size() < 2) {
            return;
        }

        int remainingNetworkBudget = (int)Math.min(
                Integer.MAX_VALUE,
                Math.max(0L, network.transferRateMbPerTick())
        );
        if (remainingNetworkBudget <= 0) {
            return;
        }

        RandomSource random = level.random;
        Map<EndpointKey, Integer> tickLoads = new HashMap<>();
        for (Endpoint source : endpoints) {
            if (remainingNetworkBudget <= 0) {
                break;
            }
            IFluidHandler sourceHandler = source.handler(level);
            if (sourceHandler == null) {
                continue;
            }
            FluidStack available = sourceHandler.drain(
                    remainingNetworkBudget,
                    IFluidHandler.FluidAction.SIMULATE
            );
            if (available.isEmpty()) {
                continue;
            }

            List<Endpoint> sinks = findSinks(level, endpoints, source.key(), available);
            if (sinks.isEmpty()) {
                continue;
            }

            int remaining = available.getAmount();
            int distributionChunk = (int)Math.max(
                    1L,
                    ((long)remaining + sinks.size() - 1L) / sinks.size()
            );
            int safety = Math.max(4, sinks.size() * 4);
            while (remaining > 0 && safety-- > 0 && !sinks.isEmpty()) {
                Endpoint sink = chooseSink(level, sinks, available, tickLoads, random);
                IFluidHandler sinkHandler = sink.handler(level);
                if (sinkHandler == null) {
                    sinks.remove(sink);
                    continue;
                }
                // Split the remaining network budget between the available sinks. This keeps
                // power-of-two-choices distribution without imposing an artificial per-block
                // transfer cap on high-tier pipes.
                int offered = Math.min(distributionChunk, remaining);
                int accepted = sinkHandler.fill(
                        available.copyWithAmount(offered),
                        IFluidHandler.FluidAction.SIMULATE
                );
                if (accepted <= 0) {
                    sinks.remove(sink);
                    continue;
                }
                FluidStack drained = sourceHandler.drain(
                        available.copyWithAmount(accepted),
                        IFluidHandler.FluidAction.EXECUTE
                );
                if (drained.isEmpty()) {
                    break;
                }
                int filled = sinkHandler.fill(
                        drained,
                        IFluidHandler.FluidAction.EXECUTE
                );
                if (filled <= 0) {
                    sinks.remove(sink);
                    continue;
                }
                remaining -= filled;
                remainingNetworkBudget -= filled;
                tickLoads.merge(sink.key(), filled, Integer::sum);
            }
        }
    }

    public PipeConnectionMode connectionMode(Direction direction) {
        return this.connectionModes.getOrDefault(direction, PipeConnectionMode.CONNECTED);
    }

    public PipeConnectionMode cycleConnectionMode(Direction direction) {
        PipeConnectionMode next = this.connectionMode(direction).next();
        this.setConnectionMode(direction, next);
        return next;
    }

    public void setConnectionMode(Direction direction, PipeConnectionMode next) {
        this.connectionModes.put(direction, next);
        this.setChanged();
        if (this.level != null) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
        }
    }

    private static PipeNetwork scanNetwork(Level level, BlockPos start) {
        Set<BlockPos> pipes = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        BlockPos leader = start;
        long transferRateMbPerTick = transferRateMbPerTick(level.getBlockState(start));
        pipes.add(start);
        queue.add(start);

        while (!queue.isEmpty() && pipes.size() <= MAX_NETWORK_PIPES) {
            BlockPos current = queue.removeFirst();
            if (comparePositions(current, leader) < 0) {
                leader = current;
            }
            for (Direction direction : Direction.values()) {
                if (!level.getBlockState(current).getValue(FluidPipeBlock.property(direction))) {
                    continue;
                }
                BlockPos neighbor = current.relative(direction);
                if (pipes.contains(neighbor)
                        || !(level.getBlockState(neighbor).getBlock() instanceof FluidPipeBlock)) {
                    continue;
                }
                if (!level.getBlockState(neighbor).getValue(FluidPipeBlock.property(direction.getOpposite()))) {
                    continue;
                }
                transferRateMbPerTick = Math.min(transferRateMbPerTick, transferRateMbPerTick(level.getBlockState(neighbor)));
                pipes.add(neighbor);
                queue.add(neighbor);
            }
        }
        return new PipeNetwork(Set.copyOf(pipes), leader, transferRateMbPerTick);
    }

    private static List<Endpoint> collectEndpoints(Level level, Set<BlockPos> pipes) {
        Set<EndpointKey> seen = new HashSet<>();
        List<Endpoint> endpoints = new ArrayList<>();
        for (BlockPos pipePos : pipes) {
            for (Direction direction : Direction.values()) {
                if (!level.getBlockState(pipePos).getValue(FluidPipeBlock.property(direction))) {
                    continue;
                }
                BlockPos targetPos = pipePos.relative(direction);
                if (pipes.contains(targetPos)) {
                    continue;
                }
                Direction side = direction.getOpposite();
                EndpointKey key = new EndpointKey(targetPos.immutable(), side);
                if (!seen.add(key)) {
                    continue;
                }
                if (level.getCapability(Capabilities.FluidHandler.BLOCK, targetPos, side) != null) {
                    endpoints.add(new Endpoint(key));
                }
            }
        }
        return endpoints;
    }

    private static List<Endpoint> findSinks(
            Level level,
            List<Endpoint> endpoints,
            EndpointKey source,
            FluidStack fluid
    ) {
        List<Endpoint> sinks = new ArrayList<>();
        FluidStack smallProbe = fluid.copyWithAmount(1);
        for (Endpoint endpoint : endpoints) {
            if (endpoint.key().equals(source)) {
                continue;
            }
            IFluidHandler handler = endpoint.handler(level);
            if (handler != null
                    && handler.fill(smallProbe, IFluidHandler.FluidAction.SIMULATE) > 0) {
                sinks.add(endpoint);
            }
        }
        return sinks;
    }

    private static Endpoint chooseSink(
            Level level,
            List<Endpoint> sinks,
            FluidStack fluid,
            Map<EndpointKey, Integer> tickLoads,
            RandomSource random
    ) {
        if (sinks.size() == 1) {
            return sinks.getFirst();
        }
        Endpoint first = sinks.get(random.nextInt(sinks.size()));
        Endpoint second = sinks.get(random.nextInt(sinks.size()));
        int firstScore = sinkScore(level, first, fluid, tickLoads);
        int secondScore = sinkScore(level, second, fluid, tickLoads);
        return firstScore <= secondScore ? first : second;
    }

    private static int sinkScore(
            Level level,
            Endpoint endpoint,
            FluidStack fluid,
            Map<EndpointKey, Integer> tickLoads
    ) {
        IFluidHandler handler = endpoint.handler(level);
        int fullness = handler == null ? Integer.MAX_VALUE / 2 : fullnessScore(handler, fluid);
        return fullness + tickLoads.getOrDefault(endpoint.key(), 0);
    }

    private static int fullnessScore(IFluidHandler handler, FluidStack fluid) {
        long amount = 0L;
        long capacity = 0L;
        for (int tank = 0; tank < handler.getTanks(); tank++) {
            int tankCapacity = Math.max(0, handler.getTankCapacity(tank));
            if (tankCapacity <= 0) {
                continue;
            }
            FluidStack inTank = handler.getFluidInTank(tank);
            if (inTank.isEmpty() || inTank.is(fluid.getFluid())) {
                capacity += tankCapacity;
                amount += inTank.isEmpty() ? 0 : inTank.getAmount();
            }
        }
        if (capacity <= 0L) {
            return 0;
        }
        return (int)Math.min(Integer.MAX_VALUE / 4L, amount * 1_000_000L / capacity);
    }

    private static int comparePositions(BlockPos left, BlockPos right) {
        if (left.getY() != right.getY()) {
            return Integer.compare(left.getY(), right.getY());
        }
        if (left.getZ() != right.getZ()) {
            return Integer.compare(left.getZ(), right.getZ());
        }
        return Integer.compare(left.getX(), right.getX());
    }

    private static long transferRateMbPerTick(BlockState state) {
        return state.getBlock() instanceof FluidPipeBlock pipe
                ? pipe.transferRateMbPerTick()
                : 0L;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        for (Direction direction : Direction.values()) {
            this.connectionModes.put(direction, PipeConnectionMode.CONNECTED);
        }
        CompoundTag connections = tag.getCompound(CONNECTIONS_TAG);
        for (Direction direction : Direction.values()) {
            if (connections.contains(direction.getName())) {
                this.connectionModes.put(
                        direction,
                        PipeConnectionMode.byId(connections.getString(direction.getName()))
                );
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        CompoundTag connections = new CompoundTag();
        for (Direction direction : Direction.values()) {
            PipeConnectionMode mode = this.connectionMode(direction);
            if (mode != PipeConnectionMode.CONNECTED) {
                connections.putString(direction.getName(), mode.id());
            }
        }
        if (!connections.isEmpty()) {
            tag.put(CONNECTIONS_TAG, connections);
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        this.saveAdditional(tag, registries);
        return tag;
    }

    private record PipeNetwork(Set<BlockPos> pipes, BlockPos leader, long transferRateMbPerTick) {
    }

    private record Endpoint(EndpointKey key) {
        @Nullable
        private IFluidHandler handler(Level level) {
            return level.getCapability(Capabilities.FluidHandler.BLOCK, this.key.pos(), this.key.side());
        }
    }

    private record EndpointKey(BlockPos pos, Direction side) {
    }
}
