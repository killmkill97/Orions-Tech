package dev.spacedcore.snet;

import dev.spacedcore.registry.NFContent;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.ChunkEvent;

/** Server-thread topology, shared across stations. Cached values retain positions only. */
public final class SNet {
    private static final Map<ServerLevel, Index> LEVELS = new WeakHashMap<>();
    private static final Direction[] SIDES = Direction.values();
    private static final class Index {
        final Map<BlockPos, SNet> byStation = new HashMap<>();
        final Map<Long, Set<SNet>> byChunk = new HashMap<>();

        void invalidate(long key) {
            var affected = byChunk.get(key);
            if (affected == null) return;
            Logistics.invalidate();
            for (var net : List.copyOf(affected)) {
                for (var station : net.stations) byStation.remove(station, net);
                for (var assembler : net.assemblers) byStation.remove(assembler, net);
                for (long chunk : net.chunks) {
                    var group = byChunk.get(chunk);
                    group.remove(net);
                    if (group.isEmpty()) byChunk.remove(chunk);
                }
            }
        }
    }

    final List<BlockPos> stations = new ArrayList<>();
    final List<BlockPos> observatories = new ArrayList<>();
    final List<BlockPos> assemblers = new ArrayList<>();
    final List<BlockPos> towers = new ArrayList<>();
    private final Set<Long> chunks = new HashSet<>();
    long lastRun = Long.MIN_VALUE;

    static boolean connects(BlockState state) {
        return state.getBlock() instanceof SNetWire || state.is(NFContent.SNET_HATCH.get())
                || state.is(NFContent.ROCKET_ASSEMBLER.get())
                || state.getBlock() instanceof dev.spacedcore.snet.MissionStationBlock;
    }

    /** Remove arms saved when controllers still accepted direct wires. */
    public static void disconnectLegacyWires(ServerLevel level, BlockPos controller) {
        for (var side : SIDES) {
            var pos = controller.relative(side);
            if (!level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof SNetWire)) continue;
            var arm = dev.spacedcore.wire.CopperWireBlock.property(side.getOpposite());
            if (state.getValue(arm)) level.setBlock(pos, state.setValue(arm, false), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

    public static void changed(Level level, BlockPos pos) {
        if (level instanceof ServerLevel server) invalidate(server, ChunkPos.asLong(pos));
    }

    public static void onLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel server) invalidate(server, event.getChunk().getPos().toLong());
    }

    public static void onUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel server) invalidate(server, event.getChunk().getPos().toLong());
    }

    private static void invalidate(ServerLevel level, long key) {
        if (!level.getServer().isSameThread()) {
            level.getServer().execute(() -> invalidate(level, key));
            return;
        }
        var index = LEVELS.get(level);
        if (index != null) index.invalidate(key);
    }

    static SNet at(ServerLevel level, BlockPos start) {
        Index index = LEVELS.computeIfAbsent(level, ignored -> new Index());
        var net = index.byStation.get(start);
        if (net != null) return net;
        net = new SNet(level, start);
        for (var pos : net.stations) index.byStation.put(pos, net);
        for (var pos : net.assemblers) index.byStation.put(pos, net);
        for (long key : net.chunks) index.byChunk.computeIfAbsent(key, ignored -> new HashSet<>()).add(net);
        return net;
    }

    private SNet(ServerLevel level, BlockPos start) {
        var pending = new ArrayDeque<BlockPos>();
        var seen = new HashSet<BlockPos>();
        seen.add(start);
        pending.add(start);
        while (!pending.isEmpty()) {
            BlockPos pos = pending.removeFirst();
            var state = level.getBlockState(pos);
            if (state.getBlock() instanceof dev.spacedcore.snet.MissionStationBlock) stations.add(pos);
            else if (state.is(NFContent.ROCKET_ASSEMBLER.get())) assemblers.add(pos);
            else if (state.is(NFContent.SNET_HATCH.get()) && level.getBlockEntity(pos) instanceof SNetHatch.Entity hatch) {
                var controller = hatch.controller();
                if (controller != null) {
                    var address = controller.getBlockPos();
                    chunks.add(ChunkPos.asLong(address));
                    var targets = controller.getBlockState().is(NFContent.OBSERVATORY.get()) ? observatories : towers;
                    if (!targets.contains(address)) targets.add(address);
                }
            }
            boolean wire = state.getBlock() instanceof SNetWire;
            for (var side : SIDES) {
                BlockPos next = pos.relative(side);
                chunks.add(ChunkPos.asLong(next)); // including unloaded borders
                if (seen.contains(next) || !level.hasChunkAt(next)) continue;
                var neighbor = level.getBlockState(next);
                if (neighbor.getBlock() instanceof SNetWire || wire && connects(neighbor)) {
                    pending.add(next);
                    seen.add(next);
                }
            }
        }
        stations.sort(BlockPos::compareTo);
        assemblers.sort(BlockPos::compareTo);
    }
}
