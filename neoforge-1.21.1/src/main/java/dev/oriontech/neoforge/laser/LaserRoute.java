package dev.oriontech.neoforge.laser;

import dev.kmutliblock.block.entity.EnergyInputHatchBlockEntity;
import dev.kmutliblock.block.entity.EnergyOutputHatchBlockEntity;
import dev.oriontech.neoforge.substation.block.entity.SubstationControllerBlockEntity;
import dev.oriontech.neoforge.validation.LoadedChunkAccess;
import it.unimi.dsi.fastutil.longs.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

final class LaserRoute {
    private static final TagKey<Block> TRANSPARENT = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("orionstech", "laser_transparent"));
    private static final int RANGE = 256;
    private static final Direction[] DIRECTIONS = Direction.values();
    final LaserNetwork network;
    final EnergyOutputHatchBlockEntity port;
    final Ray root;
    long lastUsed;
    private final Long2ObjectOpenHashMap<Ray> splitters = new Long2ObjectOpenHashMap<>();
    private final ArrayList<Ray> order = new ArrayList<>();
    private final ArrayList<BlockEntity> changes = new ArrayList<>();
    private boolean topologyChanged = true;
    private final ArrayList<Ray> previous = new ArrayList<>();
    private long generation;

    LaserRoute(LaserNetwork network, EnergyOutputHatchBlockEntity port, Direction facing) {
        this.network = network;
        this.port = port;
        this.root = new Ray(port, facing);
    }

    // A split face or a single hatch contributes one demand to the same fair allocator.
    private static class Share {
        long demand, allotted;
    }

    private static final class Contact extends Share {
        final EnergyInputHatchBlockEntity hatch;
        final Direction face; // null for the direct end receiver
        Contact(EnergyInputHatchBlockEntity hatch, Direction face) {
            this.hatch = hatch;
            this.face = face;
        }
    }

    final class Ray extends Share {
        final BlockEntity origin;
        final Direction direction;
        final int line;
        final LongOpenHashSet columns = new LongOpenHashSet();
        final ArrayList<LaserNetwork.Bucket> buckets = new ArrayList<>();
        final ArrayList<Ray> branches = new ArrayList<>(5);
        final ArrayList<Contact> contacts = new ArrayList<>();
        final ArrayList<Share> outputs = new ArrayList<>();
        EnergyInputHatchBlockEntity receiver;
        LaserPorts.SplitterEntity splitter;
        int distance, lastPickup, cursor;
        boolean ready, closed, visible;
        long included;

        Ray(BlockEntity origin, Direction direction) {
            this.origin = origin;
            this.direction = direction;
            var p = origin.getBlockPos();
            this.line = LaserNetwork.line(direction.getAxis(),p.getX(),p.getY(),p.getZ());
            dirty();
        }

        void changed(int coordinate) {
            var p = origin.getBlockPos();
            int offset = (coordinate - direction.getAxis().choose(p.getX(),p.getY(),p.getZ()))
                    * direction.getAxisDirection().getStep();
            if (offset >= 0 && offset <= distance) dirty();
        }
        void dirty() {
            if (closed) return;
            ready = false;
            topologyChanged = true;
            network.pending.add(this);
        }
        void show(boolean on) {
            if (visible == on) return;
            visible = on;
            boolean center = receiver == null && splitter == null;
            int length = center ? lastPickup : distance;
            ((BeamDisplay.Owner)origin).beams().set(origin, direction, on ? length : 0, port.tier(), center);
            for (var contact : contacts) if (contact.face != null)
                contact.hatch.beams().contact(contact.hatch, contact.face, port.tier(), on);
        }

        private void pickups(BlockPos pos, int step) {
            if (network.collectors.isEmpty()) return;
            long key = pos.asLong();
            for (var side : DIRECTIONS) {
                // An on-axis collector blocks the beam, it must never act as an end receiver.
                if (side.getAxis() == direction.getAxis()) continue;
                var hatch = network.collectors.get(BlockPos.offset(key, side));
                if (hatch == null || hatch.isRemoved() || hatch.tier() != port.tier()) continue;
                var at = hatch.getBlockPos();
                int x = at.getX() >> 4, z = at.getZ() >> 4;
                network.watchColumn(this, ChunkPos.asLong(x, z));
                var chunk = network.level.getChunkSource().getChunkNow(x,z);
                if (chunk == null || !((LoadedChunkAccess)chunk).orionstech$isLoaded()
                        || !chunk.getFullStatus().isOrAfter(net.minecraft.server.level.FullChunkStatus.FULL)
                        || chunk.getBlockEntity(at) != hatch) continue;
                contacts.add(new Contact(hatch, side.getOpposite()));
                lastPickup = step;
            }
        }
        void scan() {
            network.scans++;
            reset(this);
            if (origin.isRemoved()) return;
            var level = network.level;
            var pos = origin.getBlockPos().mutable();
            long previousSection = Long.MIN_VALUE;
            net.minecraft.world.level.chunk.LevelChunk chunk = null;
            for (int step = 0; step <= RANGE; step++, pos.move(direction)) {
                if (level.isOutsideBuildHeight(pos)) break;
                distance = step;
                long section = SectionPos.asLong(pos);
                if (section != previousSection) {
                    network.watchColumn(this, ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
                    chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                    if (chunk == null || !((LoadedChunkAccess)chunk).orionstech$isLoaded()
                            || !chunk.getFullStatus().isOrAfter(net.minecraft.server.level.FullChunkStatus.FULL)) break;
                    network.watchSection(this,chunk,pos);
                    previousSection = section;
                }
                if (step == 0) {
                    if (chunk.getBlockEntity(pos) != origin) break;
                    if (origin == port && origin.getBlockState().getValue(BlockStateProperties.FACING) != direction) break;
                    continue;
                }
                var state = chunk.getBlockState(pos);
                if (state.getBlock() instanceof LaserPorts.Collector) break;
                if (state.getBlock() instanceof LaserPorts.Input input) {
                    if (input.tier() == port.tier() && state.getValue(BlockStateProperties.FACING) == direction.getOpposite()
                            && chunk.getBlockEntity(pos) instanceof EnergyInputHatchBlockEntity hatch) {
                        receiver = hatch;
                        contacts.add(new Contact(hatch, null));
                    }
                    break;
                }
                if (state.getBlock() instanceof LaserPorts.Distributor) {
                    if (state.getValue(BlockStateProperties.FACING) == direction.getOpposite()
                            && !splitters.containsKey(pos.asLong())
                            && chunk.getBlockEntity(pos) instanceof LaserPorts.SplitterEntity node) {
                        splitter = node;
                        splitters.put(pos.asLong(), this);
                        for (Direction face : DIRECTIONS) if (face != direction.getOpposite()) branches.add(new Ray(node, face));
                    }
                    break;
                }
                if (!state.isAir() && !state.is(TRANSPARENT)) break;
                pickups(pos, step);
            }
            ready = true;
            topologyChanged = true;
        }
    }

    /** Iterative subtree removal also tears down waits on missing chunks. */
    private void reset(Ray parent) {
        var stack = new ArrayDeque<Ray>();
        stack.push(parent);
        while (!stack.isEmpty()) {
            var ray = stack.pop();
            if (ray != parent) ray.closed = true;
            network.pending.remove(ray);
            ray.show(false);
            network.unwatch(ray);
            if (ray.splitter != null) splitters.remove(ray.splitter.getBlockPos().asLong(),ray);
            for (var child : ray.branches) stack.push(child);
            ray.branches.clear();
            ray.contacts.clear();
            ray.outputs.clear();
            ray.lastPickup = 0;
            ray.splitter = null;
            ray.receiver = null;
            ray.ready = false;
        }
        topologyChanged = true;
    }

    void close() { root.closed = true; reset(root); order.clear(); }

    private void rebuildOrder() {
        generation++;
        previous.clear();
        previous.addAll(order);
        order.clear();
        // A hatch beside two branches still has one buffer and one per-tick limit.
        var assigned = new IdentityHashMap<EnergyInputHatchBlockEntity, Contact>();
        if (root.ready) order.add(root);
        for (int i = 0; i < order.size(); i++) {
            var ray = order.get(i);
            ray.included = generation;
            ray.show(!ray.contacts.isEmpty() || ray.splitter != null);
            ray.outputs.clear();
            for (var contact : ray.contacts) {
                if (assigned.putIfAbsent(contact.hatch, contact) == null) ray.outputs.add(contact);
            }
            for (var branch : ray.branches) if (branch.ready) {
                ray.outputs.add(branch);
                order.add(branch);
            }
        }
        for (var ray : previous) if (ray.included != generation) ray.show(false);
        previous.clear();
        topologyChanged = false;
    }

    void transfer(SubstationControllerBlockEntity station) {
        if (topologyChanged) rebuildOrder();
        if (order.isEmpty()) return;
        long voltage = port.getOutputVoltage();
        long available = port.drawLaser(station, voltage * port.outputAmps(), true, changes);
        if (available == 0) return;
        for (int i = order.size() - 1; i >= 0; i--) {
            var ray = order.get(i);
            ray.allotted = 0;
            long demand = 0;
            for (int j = 0; j < ray.outputs.size(); j++) {
                var output = ray.outputs.get(j);
                if (output instanceof Contact contact) {
                    contact.allotted = 0;
                    contact.demand = contact.hatch.receiveLaser(available, voltage, true, changes);
                }
                demand = Math.min(available, demand + output.demand);
            }
            ray.demand = demand;
        }
        if (topologyChanged) return;
        root.allotted = root.demand == 0 ? 0 : port.drawLaser(station, root.demand, false, changes);
        for (int i = 0; i < order.size(); i++) {
            var ray = order.get(i);
            if (ray.allotted > 0) {
                distribute(ray);
                for (int j = 0; j < ray.outputs.size(); j++) {
                    if (ray.outputs.get(j) instanceof Contact contact && contact.allotted > 0)
                        contact.hatch.receiveLaser(contact.allotted, voltage, false, changes);
                }
            }
        }
        // Publish only after all hatch balances and budgets have been committed.
        for (int i = 0; i < changes.size(); i++) changes.get(i).setChanged();
        changes.clear();
    }

    /** Share between collectors, end receivers and splitter faces, redistributing any unused power. */
    private static void distribute(Ray parent) {
        long remaining = parent.allotted;
        int size = parent.outputs.size();
        int start = parent.cursor;
        while (remaining > 0) {
            int hungry = 0;
            for (int i = 0; i < size; i++) {
                var output = parent.outputs.get(i);
                if (output.allotted < output.demand) hungry++;
            }
            if (hungry == 0) break;
            long share = Math.max(1, remaining / hungry);
            for (int i = 0; i < size && remaining > 0; i++) {
                var branch = parent.outputs.get((start + i) % size);
                long grant = Math.min(remaining, Math.min(share, branch.demand - branch.allotted));
                branch.allotted += grant;
                remaining -= grant;
                if (grant > 0) parent.cursor = (start + i + 1) % size;
            }
        }
    }
}
