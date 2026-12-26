package dev.oriontech.neoforge.heat;

import dev.oriontech.neoforge.creative.CreativeRegulator;
import dev.kmutliblock.block.entity.FluidHatchBlockEntity;
import dev.kmutliblock.multiblock.PartRole;
import dev.oriontech.neoforge.me.MeDeviceEntity;
import dev.oriontech.neoforge.pipe.PipeConnectionData;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

/** Physical pipes survive chunk unload. Only fully primed, contiguous runs share a thermal body. */
@EventBusSubscriber(modid="orionstech")
public final class HeatNetworks extends SavedData {
    public static final int VOLUME = 100;
    private static final Direction[] SIDES = Direction.values();
    private static final Map<ServerLevel,HeatNetworks> LEVELS = new IdentityHashMap<>();
    private final Map<BlockPos,Node> pipes = new HashMap<>();
    private final Map<Long,Set<Node>> chunks = new HashMap<>();
    private final Set<Node> pending = new HashSet<>();
    private final Set<Group> dirty = new HashSet<>(), live = new HashSet<>();
    private final Set<Long> checkChunks = new HashSet<>();
    private final Set<CoolingFan.Entity> fans = new HashSet<>();
    private final Set<CoolingFan.Entity> loadedFans = new HashSet<>();
    private final List<ThermalBody.Link> links = new ArrayList<>();
    private int version = -1;

    static HeatNetworks get(ServerLevel level) {
        return LEVELS.computeIfAbsent(level, l -> l.getDataStorage().computeIfAbsent(
                new Factory<>(HeatNetworks::new, HeatNetworks::load), "orionstech_heat"));
    }
    static final class Node {
        final BlockPos pos;
        FluidStack fluid = FluidStack.EMPTY;
        final List<Node> neighbors = new ArrayList<>(3);
        int ports;
        Group group;
        ThermalBody body;
        Node(BlockPos pos) { this.pos=pos.immutable(); }
        ThermalBody active() { return group == null || group.status != 0 ? null : body; }
        boolean full() { return fluid.getAmount() == VOLUME; }
    }
    static final class Group {
        final List<Node> nodes = new ArrayList<>();
        final List<Port> fluidPorts = new ArrayList<>();
        final List<Contact> contacts = new ArrayList<>();
        final List<FanPort> fans = new ArrayList<>();
        final List<RegulatorPort> regulators = new ArrayList<>();
        int status, volume, filled;
        FluidStack coolant = FluidStack.EMPTY;
        Coolants.Properties properties;
        boolean suspended, compositionChanged;
        int revision;
    }
    record Contact(Node node, HeatHatch.Entity hatch) {}
    record RegulatorPort(Node node, CreativeRegulator.Entity device) {}
    record FanPort(Node node, CoolingFan.Entity fan) {}

    void add(BlockPos pos) {
        if (pipes.containsKey(pos)) return;
        var node = new Node(pos);
        pipes.put(node.pos,node);
        for (var side : SIDES) chunks.computeIfAbsent(ChunkPos.asLong(pos.relative(side)), k -> new HashSet<>()).add(node);
        pending.add(node);
        setDirty();
    }
    void remove(BlockPos pos) {
        Node node = pipes.remove(pos);
        if (node == null) return;
        invalidate(node);
        pending.remove(node);
        for (var side : SIDES) {
            long key = ChunkPos.asLong(pos.relative(side));
            var group = chunks.get(key);
            if (group != null && group.remove(node) && group.isEmpty()) chunks.remove(key);
        }
        setDirty();
    }
    private void invalidate(Node node) {
        if (node != null && node.group != null) dirty.add(node.group);
    }
    static void fanLoaded(ServerLevel server, CoolingFan.Entity fan) {
        get(server).loadedFans.add(fan);
        changed(server, fan.getBlockPos());
    }
    public static void changed(ServerLevel server, BlockPos pos) {
        var data = get(server);
        data.invalidate(data.pipes.get(pos));
        for (var side : SIDES) data.invalidate(data.pipes.get(pos.relative(side)));
    }
    static void terminalChanged(ServerLevel server, BlockPos pos, BlockPos adjacent) {
        var data = get(server);
        var node = data.pipes.get(pos);
        if (node == null || !server.hasChunkAt(adjacent)) return;
        var side = Direction.fromDelta(adjacent.getX()-pos.getX(), adjacent.getY()-pos.getY(), adjacent.getZ()-pos.getZ());
        if (side == null) return;
        boolean connected = Heat.PIPE.get().linked(server,pos,side,PipeConnectionData.forHeat(server))
                && !data.pipes.containsKey(adjacent);
        if (connected != ((node.ports & (1<<side.ordinal())) != 0)) data.invalidate(node);
        else if (connected && node.group != null) {
            for (var port : node.group.fluidPorts) {
                if (port.pos.equals(adjacent) && port.endpoint != server.getBlockEntity(adjacent)) {
                    data.invalidate(node);
                    break;
                }
            }
        }
    }
    @SubscribeEvent public static void onLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel server) get(server);
    }
    @SubscribeEvent public static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel server) LEVELS.remove(server);
    }
    @SubscribeEvent public static void chunkLoad(ChunkEvent.Load event) { boundary(event); }
    @SubscribeEvent public static void chunkUnload(ChunkEvent.Unload event) { boundary(event); }
    private static void boundary(ChunkEvent event) {
        if (!(event.getLevel() instanceof ServerLevel server)) return;
        var data = LEVELS.get(server);
        long key = event.getChunk().getPos().toLong();
        if (data != null && data.chunks.containsKey(key)) data.checkChunks.add(key);
    }
    @SubscribeEvent public static void post(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel server) {
            var data = LEVELS.get(server);
            if (data != null) data.step(server);
        }
    }

    private static LevelChunk loadedChunk(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
    }

    private void rebuild(ServerLevel level) {
        if (version != Coolants.version) {
            version = Coolants.version;
            for (var node : pipes.values()) invalidate(node);
        }
        if (!checkChunks.isEmpty()) {
            // World reads can fire more chunk events. Leave those queued for the next tick.
            var batch = List.copyOf(checkChunks);
            checkChunks.clear();
            for (long key : batch) {
                var nodes = chunks.get(key);
                if (nodes == null) continue;
                for (Node node : List.copyOf(nodes)) {
                    var chunk = loadedChunk(level, node.pos);
                    if (chunk != null && !chunk.getBlockState(node.pos).is(Heat.PIPE.get())) remove(node.pos);
                    else invalidate(node);
                }
            }
        }
        if (pending.isEmpty() && dirty.isEmpty()) return;
        for (var old : dirty) {
            live.remove(old);
            for (var contact : old.contacts) contact.hatch.disconnect();
            for (var port : old.fans) fans.add(port.fan);
            for (var port : old.regulators) port.device.regulateHeat(null, 5);
            for (var node : old.nodes) {
                node.group = null;
                if (pipes.get(node.pos) == node) pending.add(node);
            }
        }
        dirty.clear();
        var cuts = PipeConnectionData.forHeat(level);
        var rebuilt = new ArrayList<Group>();
        var seeds = List.copyOf(pending);
        pending.clear();
        for (var seed : seeds) {
            if (seed.group != null || pipes.get(seed.pos) != seed) continue;
            var group = new Group();
            rebuilt.add(group);
            group.nodes.add(seed);
            seed.group = group;
            for (int i=0; i<group.nodes.size(); i++) {
                var n = group.nodes.get(i);
                n.neighbors.clear();
                boolean loaded = loadedChunk(level, n.pos) != null;
                if (!loaded) group.suspended = true;
                var settings = cuts.at(n.pos);
                for (Direction side : SIDES) {
                    if (settings.cut(side)) continue;
                    BlockPos next = n.pos.relative(side);
                    var neighbor = pipes.get(next);
                    if (neighbor != null) {
                        if (cuts.at(next).cut(side.getOpposite())) continue;
                        n.neighbors.add(neighbor);
                        if (neighbor.group == null) {
                            neighbor.group = group;
                            group.nodes.add(neighbor);
                        }
                        continue;
                    }
                    int bit = 1 << side.ordinal();
                    var chunk = loaded ? loadedChunk(level, next) : null;
                    if (chunk == null) {
                        if ((n.ports & bit) != 0) group.suspended = true;
                        continue;
                    }
                    n.ports &= ~bit;
                    if (!Heat.PIPE.get().terminal(chunk.getBlockState(next),side.getOpposite())) continue;
                    n.ports |= bit;
                    var entity = chunk.getBlockEntity(next);
                    if (entity instanceof HeatHatch.Entity hatch) {
                        hatch.contact = n;
                        group.contacts.add(new Contact(n,hatch));
                    } else if (entity instanceof CoolingFan.Entity fan) group.fans.add(new FanPort(n,fan));
                    else if (entity instanceof CreativeRegulator.Entity device) group.regulators.add(new RegulatorPort(n,device));
                    else if (entity instanceof FluidHatchBlockEntity fluid)
                        group.fluidPorts.add(new Port(n,fluid,fluid.getFluidHandler(),fluid.role()==PartRole.FLUID_INPUT));
                    else if (entity instanceof MeDeviceEntity me)
                        group.fluidPorts.add(new Port(n,me,me.fluids(),me.role()==PartRole.FLUID_INPUT));
                }
            }
            if (!group.contacts.isEmpty() || !group.fluidPorts.isEmpty() || !group.fans.isEmpty() || !group.regulators.isEmpty()) live.add(group);
        }
        rebuildBodies(rebuilt);
        setDirty();
    }

    // Redistribute each old body's exact micro-HU once, even when a cut and a join occur together.
    private void rebuildBodies(List<Group> changed) {
        var overlap = new IdentityHashMap<ThermalBody,Map<ThermalBody,Integer>>();
        var queue = new ArrayList<Node>();
        var visited = new HashSet<Node>();
        for (var group : changed) {
            group.compositionChanged = false;
            group.filled = 0;
            group.status = group.suspended ? 1 : 0;
            group.coolant = FluidStack.EMPTY;
            group.properties = null;
            for (var n : group.nodes) {
                if (n.fluid.isEmpty()) continue;
                if (group.coolant.isEmpty()) group.coolant = n.fluid.copyWithAmount(1);
                else if (!FluidStack.isSameFluidSameComponents(group.coolant,n.fluid)) group.status = 2;
                if (n.full()) group.filled++;
            }
            if (!group.coolant.isEmpty()) group.properties = Coolants.get(group.coolant.getFluid());
            if (group.status == 0 && group.properties == null) group.status = group.coolant.isEmpty() ? 3 : 4;
            group.volume = 0;
            for (var seed : group.nodes) {
                group.volume += seed.fluid.getAmount();
                if (!seed.full()) { seed.body = null; continue; }
                if (!visited.add(seed)) continue;
                queue.clear();
                queue.add(seed);
                for (int i=0; i<queue.size(); i++) {
                    for (var next : queue.get(i).neighbors) {
                        if (next.full() && FluidStack.isSameFluidSameComponents(seed.fluid,next.fluid)
                                && visited.add(next)) queue.add(next);
                    }
                }
                var properties = Coolants.get(seed.fluid.getFluid());
                var body = new ThermalBody(properties == null ? (double)queue.size() * VOLUME : properties.capacity(queue.size()));
                for (var n : queue) {
                    if (n.body != null) overlap.computeIfAbsent(n.body, key -> new LinkedHashMap<>()).merge(body,1,Integer::sum);
                    n.body = body;
                }
            }
            for (var port : group.contacts) {
                var body = port.node.active();
                port.hatch.link = body == null ? null : new ThermalBody.Link(body,group.properties.conductivity());
            }
        }
        overlap.forEach((old,targets) -> {
            int remaining = targets.values().stream().mapToInt(Integer::intValue).sum();
            long heat = old.heat();
            for (var entry : targets.entrySet()) {
                int count = entry.getValue();
                long share = heat/remaining*count + (heat%remaining)*count/remaining;
                entry.getKey().add(share);
                heat -= share;
                remaining -= count;
            }
        });
    }

    /** The distance order is built once per physical connection, never by a ticking pipe. */
    private static final class Port {
        final Node start;
        final BlockEntity endpoint;
        final BlockPos pos;
        final IFluidHandler handler;
        final boolean input;
        List<Node> order;
        int cursor, revision = -1;
        FluidStack last = FluidStack.EMPTY;

        Port(Node start, BlockEntity endpoint, IFluidHandler handler, boolean input) {
            this.start=start;
            this.endpoint=endpoint;
            this.pos=endpoint.getBlockPos();
            this.handler=handler;
            this.input=input;
        }
        boolean transfer(ServerLevel server) {
            if (endpoint.isRemoved()) {
                HeatNetworks.changed(server,pos);
                return false;
            }
            if (!server.hasChunkAt(pos) || !input && !server.hasNeighborSignal(pos)) return false;
            var group = start.group;
            if (input ? group.volume == group.nodes.size() * VOLUME : group.volume == 0) return false;
            FluidStack request = FluidStack.EMPTY;
            FluidStack offer = FluidStack.EMPTY;
            if (input) {
                for (int tank=0; tank<handler.getTanks(); tank++) {
                    var stack = handler.getFluidInTank(tank);
                    var coolant = Coolants.canonical(stack);
                    if (!coolant.isEmpty() && Coolants.get(coolant.getFluid()) != null) {
                        request = stack;
                        offer = coolant;
                        break;
                    }
                }
                if (offer.isEmpty()) return false;
                if (!FluidStack.isSameFluidSameComponents(offer,last)) {
                    last = offer.copyWithAmount(1);
                    cursor=0;
                }
            }
            if (order == null) {
                order = new ArrayList<>();
                var seen = new HashSet<Node>();
                order.add(start);
                seen.add(start);
                for (int i=0; i<order.size(); i++)
                    for (var n : order.get(i).neighbors) if (seen.add(n)) order.add(n);
            }
            if (revision != group.revision) {
                revision = group.revision;
                cursor = 0;
            }
            int left = VOLUME;
            while (left>0 && cursor<order.size()) {
                var n = order.get(cursor);
                if (input) {
                    if (n.full() || !n.fluid.isEmpty() && !FluidStack.isSameFluidSameComponents(offer,n.fluid)) {
                        cursor++;
                        continue;
                    }
                    int amount = Math.min(left,VOLUME-n.fluid.getAmount());
                    // The hatch requires its original fluid ID, even when the pipe stores the source.
                    var drained = handler.drain(request.copyWithAmount(amount),EXECUTE);
                    if (drained.isEmpty()) break;
                    if (n.fluid.isEmpty()) {
                        group.compositionChanged = true;
                        n.fluid = offer.copyWithAmount(drained.getAmount());
                    }
                    else n.fluid.grow(drained.getAmount());
                    group.volume += drained.getAmount();
                    left -= drained.getAmount();
                    if (n.full()) {
                        group.compositionChanged = true;
                        cursor++;
                    }
                } else {
                    if (n.fluid.isEmpty()) { cursor++; continue; }
                    int amount = handler.fill(n.fluid.copyWithAmount(Math.min(n.fluid.getAmount(),left)),EXECUTE);
                    if (amount <= 0) break;
                    if (n.full() || amount == n.fluid.getAmount()) group.compositionChanged = true;
                    n.fluid.shrink(amount);
                    group.volume -= amount;
                    left -= amount;
                    if (n.fluid.isEmpty()) { n.fluid=FluidStack.EMPTY; cursor++; }
                }
            }
            if (left == VOLUME) return false;
            revision = ++group.revision;
            return true;
        }
    }

    void step(ServerLevel level) {
        rebuild(level);
        links.clear();
        for (var group : live) {
            boolean modified = false;
            if (!group.suspended) {
                for (var port : group.fluidPorts) modified |= port.transfer(level);
                if (modified) {
                    if (group.compositionChanged) rebuildBodies(List.of(group));
                    setDirty();
                }
            }
            for (var port : group.contacts) {
                var hatch = port.hatch;
                hatch.flow = 0;
                if (hatch.link == null || hatch.owner == null || !hatch.owner.available()
                        || hatch.isRemoved() || !level.hasChunkAt(hatch.getBlockPos())) continue;
                hatch.link.machine = hatch.owner.body;
                links.add(hatch.link);
            }
            for (var port : group.fans) fans.add(port.fan);
        }
        ThermalBody.exchange(links);
        if (!loadedFans.isEmpty()) {
            fans.addAll(loadedFans);
            loadedFans.clear();
        }
        for (var fan : fans) fan.contact = null;
        for (var group : live) {
            for (var port : group.contacts) {
                var hatch = port.hatch;
                if (hatch.link == null || hatch.link.transfer == 0) continue;
                hatch.flow = hatch.link.transfer;
                hatch.link.transfer = 0;
                if (hatch.owner != null) hatch.owner.changed();
                setDirty();
            }
            // Supply before absorption so the result does not depend on pipe traversal order.
            if (!group.regulators.isEmpty()) {
                regulate(group, false);
                regulate(group, true);
            }
            for (var port : group.fans) {
                if (port.node.active() != null) port.node.body.beginCooling();
                var other = port.fan.contact;
                if (other == null || other.active() == null || port.node.active() != null
                        && port.node.body.rise() > other.body.rise()) port.fan.contact = port.node;
            }
        }
        for (var fan : fans) if (!fan.isRemoved() && level.hasChunkAt(fan.getBlockPos())) {
            fan.cool(level);
            if (fan.removed > 0) setDirty();
        }
        fans.clear();
    }

    private void regulate(Group group, boolean absorbing) {
        for (var port : group.regulators) {
            var device = port.device;
            if (device.isRemoved() || device.absorbing() != absorbing) continue;
            var body = port.node.active();
            if (device.regulateHeat(body, group.status != 0 ? group.status : body == null ? 3 : 0)) setDirty();
        }
    }

    static void inspect(ServerLevel level, BlockPos pos, Player player) {
        var node=get(level).pipes.get(pos);
        if (node == null || node.group == null) return;
        int status=node.group.status;
        player.displayClientMessage(status == 0 ? Component.translatable("heat.orionstech.pipe_fill",
                node.fluid.isEmpty() ? Component.literal("—") : node.fluid.getHoverName(),node.fluid.getAmount())
                : Component.translatable("heat.orionstech.state."+status),true);
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var bodies = new IdentityHashMap<ThermalBody,Integer>();
        var values = new ListTag();
        var records = new ListTag();
        for (var n : pipes.values()) {
            var entry = new CompoundTag();
            entry.putLong("Pos",n.pos.asLong());
            entry.putInt("Ports",n.ports);
            if (!n.fluid.isEmpty()) entry.put("Fluid",n.fluid.save(registries));
            if (n.body != null && n.body.heat()>0) {
                int id = bodies.computeIfAbsent(n.body,b -> {
                    values.add(LongTag.valueOf(b.heat()));
                    return values.size();
                });
                entry.putInt("Region",id);
            }
            records.add(entry);
        }
        tag.put("Regions",values);
        tag.put("Pipes",records);
        return tag;
    }
    static HeatNetworks load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new HeatNetworks();
        var bodies = new ArrayList<ThermalBody>();
        for (var v : tag.getList("Regions",Tag.TAG_LONG)) {
            var body = new ThermalBody(1);
            body.setHeat(((LongTag)v).getAsLong());
            bodies.add(body);
        }
        for (var v : tag.getList("Pipes",Tag.TAG_COMPOUND)) {
            var entry = (CompoundTag)v;
            var pos = BlockPos.of(entry.getLong("Pos"));
            data.add(pos);
            var n=data.pipes.get(pos);
            n.ports=entry.getInt("Ports");
            if (entry.contains("Fluid")) n.fluid=Coolants.canonical(FluidStack.parseOptional(registries,entry.getCompound("Fluid")));
            int id=entry.getInt("Region");
            if (id>0 && id<=bodies.size()) n.body=bodies.get(id-1);
        }
        return data;
    }
}
