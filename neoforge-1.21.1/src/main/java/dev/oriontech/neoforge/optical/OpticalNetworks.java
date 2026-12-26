package dev.oriontech.neoforge.optical;

import dev.oriontech.neoforge.api.rdu.RduCapabilities;
import dev.oriontech.neoforge.api.rdu.RduStorage;
import dev.oriontech.neoforge.pipe.PipeConnectionData;
import dev.oriontech.neoforge.pipe.PipePort;
import dev.spacedcore.block.entity.ItemBusBlockEntity;
import dev.oriontech.neoforge.databank.DataAccessHatch;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import static dev.oriontech.neoforge.pipe.NetworkPipe.FACES;

/** Cable components are passive. Only topology or data changes queue work. */
@EventBusSubscriber(modid = "orionstech")
public final class OpticalNetworks {
    private static final Map<ServerLevel, OpticalNetworks> LEVELS = new IdentityHashMap<>();
    private final Map<BlockPos, Network> cables = new HashMap<>();
    private final Map<Long, Set<Network>> chunks = new HashMap<>();
    private final Set<BlockPos> pending = new HashSet<>();

    private Set<BlockPos> relays;
    private final Map<BlockPos, StickWatch> sticks = new HashMap<>();

    // Writing through the item capability bypasses Container.setChanged. Compare immutable
    // component references only, without copying NBT or looking up capabilities on idle ticks.
    private static final class StickWatch {
        final ItemBusBlockEntity bus;
        private ItemStack stack;
        private CustomData data;

        StickWatch(ItemBusBlockEntity bus) {
            this.bus = bus;
            capture();
        }

        void capture() {
            stack = bus.getItem(0);
            data = stack.get(DataComponents.CUSTOM_DATA);
        }

        boolean changed() {
            return stack != bus.getItem(0) || data != stack.get(DataComponents.CUSTOM_DATA);
        }
    }

    private record Endpoint(BlockPos pos, RduStorage storage) {}

    private static final class Network {
        final Set<BlockPos> points = new HashSet<>();
        final Map<BlockPos, EnumSet<PipePort>> hatches = new TreeMap<>();
        final Set<Long> watched = new HashSet<>();
        int cursor;
        boolean valid = true;
    }

    public static void wake(ServerLevel level, BlockPos hatch) {
        var graphs = LEVELS.computeIfAbsent(level, l -> new OpticalNetworks());
        // Account for our own transfers now so a closed route cannot restart every tick.
        var watch = graphs.sticks.get(hatch);
        if (watch != null) watch.capture();
        (graphs.relays == null ? graphs.pending : graphs.relays).add(hatch.immutable());
    }

    public static void changed(ServerLevel level, BlockPos pos) {
        var graphs = LEVELS.computeIfAbsent(level, l -> new OpticalNetworks());
        graphs.invalidate(graphs.cables.get(pos));
        for (var side : FACES) graphs.invalidate(graphs.cables.get(pos.relative(side)));
        graphs.pending.add(pos.immutable());
    }

    private void invalidate(Network net) {
        if (net == null || !net.valid) return;
        net.valid = false;
        pending.addAll(net.hatches.keySet());
        for (var pos : net.hatches.keySet()) sticks.remove(pos);
        for (var pos : net.points) cables.remove(pos, net);
        for (long key : net.watched) {
            var group = chunks.get(key);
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
        var graphs = LEVELS.get(level);
        if (graphs == null) return;
        var group = graphs.chunks.get(event.getChunk().getPos().toLong());
        if (group != null) List.copyOf(group).forEach(graphs::invalidate);
    }

    @SubscribeEvent public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var graphs = LEVELS.get(level);
        if (graphs == null) return;
        for (var watch : graphs.sticks.values()) {
            if (watch.bus.isRemoved() || !watch.changed()) continue;
            watch.capture();
            var pos = watch.bus.getBlockPos();
            level.blockEntityChanged(pos);
            graphs.pending.add(pos);
        }
        if (!graphs.pending.isEmpty()) graphs.step(level);
    }

    private void step(ServerLevel level) {
        Set<BlockPos> work = new LinkedHashSet<>(pending);
        pending.clear();
        // Hatches can bridge networks. Track successful transfers only for this wave.
        var routes = new HashMap<BlockPos, Set<BlockPos>>();
        while (!work.isEmpty()) {
            var ready = networksFor(level, work);
            work.clear();
            relays = work;
            try {
                for (var net : ready) {
                    if (net.valid && net.hatches.size() > 1) transfer(level, net, routes);
                }
            } finally {
                relays = null;
            }
        }
    }

    private Set<Network> networksFor(ServerLevel level, Set<BlockPos> work) {
        var ready = new LinkedHashSet<Network>();
        var cable = OpticalDataCable.BLOCK.get();
        for (var pos : work) {
            if (!level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            if (state.is(cable)) ready.add(network(level, pos));
            if (OpticalDataCable.isTerminal(state)) {
                for (var d : FACES) {
                    var next = pos.relative(d);
                    if (level.hasChunkAt(next) && level.getBlockState(next).is(cable))
                        ready.add(network(level, next));
                }
            }
        }
        return ready;
    }

    private Network network(ServerLevel level, BlockPos start) {
        var cached = cables.get(start);
        if (cached != null) return cached;
        var net = new Network();
        var cable = OpticalDataCable.BLOCK.get();
        var settings = PipeConnectionData.forOptical(level);
        var queue = new ArrayDeque<BlockPos>();
        queue.add(start);
        net.points.add(start);
        while (!queue.isEmpty()) {
            var pos = queue.removeFirst();
            invalidate(cables.get(pos));
            cables.put(pos, net);
            // Rebuild visible arms at chunk boundaries, including restored connections.
            cable.refresh(level, pos, settings);
            var state = level.getBlockState(pos);
            for (var d : FACES) {
                var next = pos.relative(d);
                net.watched.add(ChunkPos.asLong(next));
                if (!OpticalDataCable.connected(state, d)) continue;
                if (level.getBlockState(next).is(cable)) {
                    if (net.points.add(next)) queue.addLast(next);
                } else {
                    var port = OpticalDataCable.effectivePort(level.getBlockState(next), PipePort.decode(settings.at(pos).modes(), d));
                    if (port == PipePort.NONE) continue;
                    net.hatches.computeIfAbsent(next, key -> EnumSet.noneOf(PipePort.class)).add(port);
                }
            }
        }
        for (long key : net.watched) chunks.computeIfAbsent(key, k -> new HashSet<>()).add(net);
        return net;
    }

    private static boolean loopsBack(Map<BlockPos, Set<BlockPos>> routes, BlockPos source, BlockPos destination) {
        if (source.equals(destination)) return true;
        if (!routes.containsKey(destination)) return false;
        var queue = new ArrayDeque<BlockPos>();
        var seen = new HashSet<BlockPos>();
        queue.add(destination);
        while (!queue.isEmpty()) {
            var pos = queue.removeFirst();
            if (source.equals(pos)) return true;
            if (seen.add(pos)) queue.addAll(routes.getOrDefault(pos, Set.of()));
        }
        return false;
    }

    private void transfer(ServerLevel level, Network net, Map<BlockPos, Set<BlockPos>> routes) {
        var sources = new ArrayList<Endpoint>();
        var destinations = new ArrayList<Endpoint>();
        for (var entry : net.hatches.entrySet()) {
            var pos = entry.getKey();
            var entity = level.hasChunkAt(pos) ? level.getBlockEntity(pos) : null;
            if (entity instanceof DataAccessHatch.Entity port && !port.isRemoved()) {
                boolean supplies = port.output();
                if (entry.getValue().contains(supplies ? PipePort.OUTPUT : PipePort.INPUT) && port.capacity() > 0)
                    (supplies ? sources : destinations).add(new Endpoint(port.node(), port));
                continue;
            }
            if (!(entity instanceof ItemBusBlockEntity bus)
                    || bus.isRemoved() || !bus.isDataHatch()) {
                invalidate(net);
                return;
            }
            var watch = sticks.get(pos);
            if (watch == null || watch.bus != bus) sticks.put(pos, new StickWatch(bus));
            var storage = level.getCapability(RduCapabilities.BLOCK, pos, null);
            if (storage == null || storage.capacity() <= 0) continue;
            var endpoint = new Endpoint(pos, storage);
            if (entry.getValue().contains(PipePort.OUTPUT)) sources.add(endpoint);
            if (entry.getValue().contains(PipePort.INPUT)) destinations.add(endpoint);
        }
        if (destinations.isEmpty()) return;
        for (var source : sources) {
            var sender = source.storage();
            var data = sender.contents().orElse(null);
            if (data == null || data.amount() == 0) continue;
            int start = net.cursor % destinations.size();
            for (int i = 0; i < destinations.size() && data.amount() > 0; i++) {
                int index = (start + i) % destinations.size();
                var destination = destinations.get(index);
                if (loopsBack(routes, source.pos(), destination.pos())) continue;
                var receiver = destination.storage();
                long offer = data.amount();
                if (sender instanceof DataAccessHatch.Entity port && receiver instanceof RduCapabilities.Hatch)
                    offer = Math.min(offer, port.allowance(receiver));
                if (offer <= 0) continue;
                long accepted = receiver.insert(data.withAmount(offer), true);
                if (accepted <= 0) continue;
                long extracted = sender.extract(data.withAmount(accepted), false);
                if (extracted <= 0) continue;
                long moved = receiver.insert(data.withAmount(extracted), false);
                if (moved < extracted) {
                    var refund = data.withAmount(extracted - moved);
                    if (sender instanceof DataAccessHatch.Entity port) port.refund(refund);
                    else sender.insert(refund, false);
                }
                if (moved > 0) {
                    routes.computeIfAbsent(source.pos(), key -> new HashSet<>()).add(destination.pos());
                    data = data.withAmount(data.amount() - moved);
                    net.cursor = index + 1;
                }
            }
        }
    }
}
