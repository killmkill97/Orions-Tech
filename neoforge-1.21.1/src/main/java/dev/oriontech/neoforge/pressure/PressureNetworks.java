package dev.oriontech.neoforge.pressure;

import dev.oriontech.neoforge.creative.CreativeRegulator;
import dev.oriontech.neoforge.pipe.PipeConnectionData;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** Loaded topology only. A sleeping component is woken by a hatch mutation or a local rebuild. */
@EventBusSubscriber(modid="orionstech")
public final class PressureNetworks {
    private static final Map<ServerLevel,PressureNetworks> LEVELS=new IdentityHashMap<>();
    private final Map<BlockPos,Network> index=new HashMap<>();
    private final Map<Long,Set<Network>> chunks=new HashMap<>();
    private final Set<BlockPos> seeds=new HashSet<>();
    private final Set<Network> active=new LinkedHashSet<>();

    public static void changed(ServerLevel level,BlockPos pos) {
        var graphs=LEVELS.computeIfAbsent(level,l->new PressureNetworks());
        graphs.invalidate(graphs.index.get(pos));
        for (var side:PressurePipe.FACES) graphs.invalidate(graphs.index.get(pos.relative(side)));
    }

    static void hatchChanged(ServerLevel level,BlockPos pos) {
        changed(level,pos);
        LEVELS.get(level).seeds.add(pos.immutable());
    }

    public static void wake(ServerLevel level,BlockPos pos) {
        var graphs=LEVELS.computeIfAbsent(level,l->new PressureNetworks());
        var net=graphs.index.get(pos);
        if (net==null) graphs.seeds.add(pos.immutable());
        else if (net.hatches.size()>1 || !net.regulators.isEmpty()) graphs.active.add(net);
    }

    private void invalidate(Network net) {
        if (net==null || !net.valid) return;
        net.valid=false;
        active.remove(net);
        for (var unit : net.regulators) {
            unit.transfer = 0;
            unit.status = 5;
        }
        for (var endpoint:net.hatches) seeds.add(endpoint.getBlockPos());
        for (var pos:net.positions) index.remove(pos,net);
        for (long key:net.chunks) {
            var group=chunks.get(key);
            group.remove(net);
            if (group.isEmpty()) chunks.remove(key);
        }
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) LEVELS.remove(level);
    }
    @SubscribeEvent public static void load(ChunkEvent.Load event) { boundary(event); }
    @SubscribeEvent public static void unloadChunk(ChunkEvent.Unload event) { boundary(event); }

    private static void boundary(ChunkEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var graphs=LEVELS.get(level);
        if (graphs==null) return;
        var group=graphs.chunks.get(event.getChunk().getPos().toLong());
        if (group!=null) List.copyOf(group).forEach(graphs::invalidate);
    }

    @SubscribeEvent public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var graphs=LEVELS.get(level);
        if (graphs!=null) graphs.step(level);
    }

    private void step(ServerLevel level) {
        if (!seeds.isEmpty()) {
            var pending=List.copyOf(seeds);
            seeds.clear();
            for (var pos:pending) {
                if (index.containsKey(pos) || !level.hasChunkAt(pos)
                        || !(level.getBlockEntity(pos) instanceof PressureHatch.Entity hatch) || hatch.isRemoved()) continue;
                var net=new Network(level,pos);
                for (var point:net.positions) {
                    invalidate(index.get(point));
                    index.put(point,net);
                }
                for (long key:net.chunks) chunks.computeIfAbsent(key,k->new HashSet<>()).add(net);
                if (net.hatches.size()>1 || !net.regulators.isEmpty()) active.add(net);
            }
        }
        if (active.isEmpty()) return;
        // Explosions may synchronously invalidate other components.
        for (var net:List.copyOf(active)) {
            if (!net.valid) continue;
            for (int i=0;i<net.hatches.size();i++) {
                var hatch=net.hatches.get(i);
                if (hatch.isRemoved() || !level.hasChunkAt(hatch.getBlockPos())) {
                    invalidate(net);
                    break;
                }
                net.values[net.ports[i]]=hatch.stored();
            }
            if (!net.valid) continue;
            for (int i=0;i<net.regulators.size();i++) {
                var unit = net.regulators.get(i);
                if (unit.isRemoved() || !level.hasChunkAt(unit.getBlockPos())) {
                    invalidate(net);
                    break;
                }
                unit.status = 0;
                net.values[net.fixed[i]] = unit.pressure();
            }
            if (!net.valid) continue;
            boolean moved = net.flow.balance(net.values);
            for (int i=0;i<net.regulators.size();i++) net.regulators.get(i).transfer = net.flow.transferred(i);
            if (!moved) {
                active.remove(net);
                continue;
            }
            // Commit all deltas before touching the world.
            for (int i=0;i<net.hatches.size();i++) net.hatches.get(i).commit(net.values[net.ports[i]]);
            for (var hatch:net.hatches) hatch.checkRating();
        }
    }

    private static final class Network {
        final List<BlockPos> positions=new ArrayList<>();
        final Set<Long> chunks=new HashSet<>();
        final List<PressureHatch.Entity> hatches=new ArrayList<>();
        final List<CreativeRegulator.Entity> regulators=new ArrayList<>();
        final int[] ports, fixed, values;
        final PressureFlow flow;
        boolean valid=true;

        Network(ServerLevel level,BlockPos start) {
            var data=PipeConnectionData.forPressure(level);
            var ids=new HashMap<BlockPos,Integer>();
            var edges=new ArrayList<int[]>();
            var capacities=new ArrayList<Integer>();
            var terminals=new ArrayList<Integer>();
            var controls=new ArrayList<Integer>();
            positions.add(start);
            ids.put(start,0);
            int[] neighbors=new int[6];
            for (int i=0;i<positions.size();i++) {
                var pos=positions.get(i);
                chunks.add(ChunkPos.asLong(pos));
                var state=level.getBlockState(pos);
                int count=0;
                if (state.getBlock() instanceof PressurePipe pipe) {
                    capacities.add(pipe.throughput);
                    pipe.refresh(level,pos,data);
                    for (var side:PressurePipe.FACES) {
                        var next=pos.relative(side);
                        chunks.add(ChunkPos.asLong(next));
                        if (pipe.linked(level,pos,side,data)) neighbors[count++]=id(ids,next);
                    }
                } else if (level.getBlockEntity(pos) instanceof CreativeRegulator.Entity unit && !unit.heat) {
                    // Only a real hatch seeds the graph. Creative contacts are always leaf nodes.
                    capacities.add(0);
                    controls.add(i);
                    regulators.add(unit);
                    neighbors[count++] = ids.get(pos.relative(state.getValue(CreativeRegulator.FACING)));
                } else {
                    capacities.add(Integer.MAX_VALUE);
                    if (level.getBlockEntity(pos) instanceof PressureHatch.Entity hatch) {
                        terminals.add(i);
                        hatches.add(hatch);
                        var side=state.getValue(PressureHatch.FACING);
                        var next=pos.relative(side);
                        chunks.add(ChunkPos.asLong(next));
                        if (level.hasChunkAt(next) && level.getBlockState(next).getBlock() instanceof PressurePipe
                                && !data.at(next).cut(side.getOpposite())) neighbors[count++]=id(ids,next);
                    }
                }
                edges.add(Arrays.copyOf(neighbors,count));
            }
            ports=terminals.stream().mapToInt(Integer::intValue).toArray();
            fixed=controls.stream().mapToInt(Integer::intValue).toArray();
            values=new int[positions.size()];
            flow=new PressureFlow(edges.toArray(int[][]::new),capacities.stream().mapToInt(Integer::intValue).toArray(),ports,fixed);
        }

        private int id(Map<BlockPos,Integer> ids,BlockPos pos) {
            return ids.computeIfAbsent(pos,key->{positions.add(key);return positions.size()-1;});
        }
    }
}
