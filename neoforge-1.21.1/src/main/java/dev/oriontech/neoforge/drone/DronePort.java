package dev.oriontech.neoforge.drone;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.multiblock.MultiblockDefinitions;
import dev.oriontech.neoforge.registry.ModDronePort;
import dev.oriontech.neoforge.substation.SubstationChunkRevision;
import java.lang.ref.WeakReference;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** One outbound flight per controller. Receiving never takes ownership of the manifest. */
public final class DronePort {
    public enum Phase {
        CHARGE, IDLE, LIFT, OUTBOUND, LAND, UNLOAD, RETURN_LIFT, INBOUND, DOCK;
        boolean away() { return this != CHARGE && this != IDLE; }
        boolean transit() { return this == OUTBOUND || this == INBOUND; }
    }
    public enum Hold { NONE, STRUCTURE, OFFLINE, DISCONNECTED, REMOTE, SIGNAL, ENERGY, SKY, FILTER, FULL, REFUND, RESERVE, BATTERY }

    public record View(Phase phase, Hold hold, int elapsed, int duration, long items, long fluid,
                       long stored, long capacity, long shipment, long at) {
        static final View OFF = new View(Phase.CHARGE, Hold.OFFLINE, 0, 100, 0, 0, 0, 0, 0, 0);

        public double progress(long now, float partial) {
            double delta = hold == Hold.NONE ? Math.clamp(now - at + partial, 0.0, 12.0) : 0;
            return Math.min(duration, elapsed + delta);
        }
        CompoundTag tag() {
            var tag = new CompoundTag();
            tag.putString("State", phase.name());
            tag.putString("Hold", hold.name());
            tag.putInt("Elapsed", elapsed);
            tag.putInt("Duration", duration);
            tag.putLong("Items", items);
            tag.putLong("Fluid", fluid);
            tag.putLong("Battery", stored);
            tag.putLong("Capacity", capacity);
            tag.putLong("Delivery", shipment);
            tag.putLong("Time", at);
            return tag;
        }
        static View read(CompoundTag tag) {
            if (!tag.contains("State")) return OFF;
            return new View(Phase.valueOf(tag.getString("State")), Hold.valueOf(tag.getString("Hold")),
                    tag.getInt("Elapsed"), tag.getInt("Duration"), tag.getLong("Items"), tag.getLong("Fluid"),
                    tag.getLong("Battery"), tag.getLong("Capacity"), tag.getLong("Delivery"), tag.getLong("Time"));
        }
        boolean changed(View old) {
            return phase != old.phase || hold != old.hold || items != old.items || fluid != old.fluid
                    || stored != old.stored || capacity != old.capacity || shipment != old.shipment
                    || duration != old.duration || elapsed < old.elapsed || elapsed >= old.elapsed + 10;
        }
    }

    final ApiMachineControllerBlockEntity owner;
    UUID id = UUID.randomUUID();
    private UUID peerId;
    BlockPos peer;
    private DroneCargo.Ports ports;
    private DroneCargo cargo = new DroneCargo();
    private DroneCargo refund = new DroneCargo();
    private DroneEnergy energy = new DroneEnergy();
    private Phase phase = Phase.CHARGE;
    private Hold hold = Hold.STRUCTURE;
    private int elapsed;
    private int travel;
    private boolean checkBroken;
    private Object definition;
    private Watch[] columns;
    private Direction orientation;
    View local = View.OFF, incoming = View.OFF;
    // Client-side phase anchors. A power stall can freeze the rotors but must not leave
    // an empty crate on the pad after unloading. Repeated sync packets keep these times.
    long loadedAt, unloadedAt;

    public DronePort(ApiMachineControllerBlockEntity owner) { this.owner = owner; }
    public View status() { return local; }
    boolean away() { return phase.away(); }
    void resize(ConfigurationHatch.Entity config) {
        if (away() || ports == null || ports.config != config) return;
        energy.resize(config.capacity());
        owner.setChanged();
    }
    public View incoming() { return incoming; }
    public BlockPos destination() { return peer; }
    BlockPos pos() { return owner.getBlockPos(); }
    Direction facing() { return owner.getBlockState().getValue(MachineControllerBlock.FACING); }
    private BlockPos offset(int x, int z) {
        return pos().relative(facing().getClockWise(), x).relative(facing().getOpposite(), z);
    }

    private static final class Watch {
        final int x, z;
        WeakReference<LevelChunk> chunk = new WeakReference<>(null);
        long revision;
        Watch(int x, int z) { this.x = x; this.z = z; }
        LevelChunk get(ServerLevel level) { return level.getChunkSource().getChunkNow(x, z); }
        boolean changed(LevelChunk current) {
            if (!(current instanceof SubstationChunkRevision tracked)) return true;
            long value = tracked.orionstech$blockRevision();
            if (chunk.get() == current && revision == value) return false;
            chunk = new WeakReference<>(current);
            revision = value;
            return true;
        }
    }

    private void watch() {
        orientation = facing();
        var a = offset(-4, 0);
        var b = offset(1, 3);
        var list = new ArrayList<Watch>(4);
        for (int x = Math.min(a.getX(), b.getX()) >> 4; x <= Math.max(a.getX(), b.getX()) >> 4; x++)
            for (int z = Math.min(a.getZ(), b.getZ()) >> 4; z <= Math.max(a.getZ(), b.getZ()) >> 4; z++)
                list.add(new Watch(x, z));
        columns = list.toArray(Watch[]::new);
        ports = null;
    }

    public boolean loaded(ServerLevel level) {
        if (orientation != facing()) watch();
        for (var column : columns) if (column.get(level) == null) return false;
        return true;
    }

    public boolean ready(ServerLevel level) {
        if (orientation != facing()) watch();
        var current = MultiblockDefinitions.get(ModDronePort.ID).orElse(null);
        boolean changed = ports == null || definition != current;
        for (var column : columns) {
            var chunk = column.get(level);
            if (chunk == null) {
                ports = null;
                return false;
            }
            changed |= column.changed(chunk);
        }
        if (changed) {
            definition = current;
            owner.refreshStructure(level);
            ports = new DroneCargo.Ports();
            if (owner.isFormed()) for (var pos : owner.droneParts()) ports.add(level.getBlockEntity(pos));
            if (ports.config != null) {
                ports.config.bind(pos());
                resize(ports.config);
            }
        }
        return owner.isFormed() && ports.config != null && !ports.power.isEmpty();
    }

    // WORLD_SURFACE includes glass and other non-opaque blocks. Check the actual 2x2 pad only.
    private boolean open(ServerLevel level, boolean visitor) {
        int first = visitor ? -3 : -1;
        for (int x = first; x <= first + 1; x++) for (int z = 1; z <= 2; z++) {
            var pad = offset(x, z);
            if (level.getHeight(Heightmap.Types.WORLD_SURFACE, pad.getX(), pad.getZ()) > pad.getY() + 1) return false;
        }
        return true;
    }

    static DronePort find(ServerLevel level, BlockPos pos) {
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk != null && chunk.getBlockEntity(pos) instanceof ApiMachineControllerBlockEntity be
                && !be.isRemoved() ? be.drone : null;
    }

    private boolean paired(DronePort other) {
        return other != null && other.id.equals(peerId) && id.equals(other.peerId) && pos().equals(other.peer);
    }
    private void connect(DronePort other) {
        peer = other.pos();
        peerId = other.id;
        travel = Math.max(1, (int)Math.ceil(Math.sqrt(pos().distSqr(peer)) * 20 / 16));
        incoming = other.local;
        sync();
    }
    public boolean pair(ServerLevel level, DronePort other) {
        if (other == null || other == this || peer != null || other.peer != null
                || owner.getLevel() != level || other.owner.getLevel() != level
                || !ready(level) || !other.ready(level)) return false;
        connect(other);
        other.connect(this);
        return true;
    }

    public boolean unlink(ServerLevel level) {
        if (peer == null || phase.away()) return false;
        var other = find(level, peer);
        if (!paired(other) || other.phase.away()) return false;
        other.reset();
        reset();
        return true;
    }

    public void destroy(ServerLevel level) {
        if (peer == null) return;
        var other = find(level, peer);
        if (paired(other)) other.reset();
        else if (!level.hasChunkAt(peer)) DroneLinks.Broken.get(level).mark(peerId);
        peer = null;
        peerId = null;
        cargo = new DroneCargo();
        refund = new DroneCargo();
        energy = new DroneEnergy();
    }
    private void reset() {
        peer = null;
        peerId = null;
        incoming = View.OFF;
        if (phase.away()) {
            cargo = new DroneCargo();
            refund = new DroneCargo();
            energy = new DroneEnergy();
            if (ports != null && ports.config != null) energy.resize(ports.config.capacity());
            change(Phase.CHARGE);
        }
        local = snapshot();
        sync();
    }

    private DronePort resolve(ServerLevel level) {
        if (peer == null) return null;
        if (checkBroken) {
            checkBroken = false;
            if (DroneLinks.Broken.get(level).take(id)) {
                reset();
                return null;
            }
        }
        if (level.getChunkSource().getChunkNow(peer.getX() >> 4, peer.getZ() >> 4) == null) return null;
        var other = find(level, peer);
        if (paired(other)) return other;
        reset();
        return null;
    }

    public boolean tick(ServerLevel level, boolean ready) {
        var other = resolve(level);
        hold = Hold.NONE;
        boolean working = advance(level, ready, other);
        var visitor = other == null ? View.OFF : other.local;
        if (local.phase() != phase || local.hold() != hold || local.items() != cargo.itemCount + refund.itemCount
                || local.fluid() != cargo.fluidCount + refund.fluidCount || elapsed >= local.elapsed() + 10
                || local.capacity() != energy.capacity || local.shipment() != energy.shipment && energy.shipment == 0
                || local.stored() != energy.stored && (energy.stored == energy.capacity || level.getGameTime() - local.at() >= 10)
                || elapsed < local.elapsed() || visitor.changed(incoming)) {
            local = snapshot();
            incoming = visitor;
            sync();
        }
        return working;
    }

    private boolean stop(Hold reason) {
        hold = reason;
        return false;
    }

    private boolean advance(ServerLevel level, boolean ready, DronePort other) {
        if (!ready) return stop(ports == null ? Hold.OFFLINE : Hold.STRUCTURE);
        if (owner.droneBlocked()) return stop(Hold.SIGNAL);
        var rules = ports.config.rules;
        if (phase == Phase.CHARGE) {
            // A full input hatch may need the normal recharge cycle to make room for returned FE.
            if (energy.refund && rules.remainder(null, null) == DispatchRules.Remainder.RETRY) {
                energy.refund = false;
                energy.shipment = 0;
                owner.setChanged();
            }
            if (!refund.empty() || energy.refund) {
                long before = refund.itemCount + refund.fluidCount;
                long power = energy.shipment;
                refund.restore(ports);
                if (energy.refund) energy.transfer(ports, true);
                if (before != refund.itemCount + refund.fluidCount || power != energy.shipment) owner.setChanged();
                energy.refund = energy.shipment > 0;
                if (!refund.empty() || energy.refund && (elapsed >= duration() || !ports.enough(1024)))
                    return stop(Hold.REFUND);
            }
            if (elapsed < duration()) {
                if (!ports.enough(1024)) return stop(Hold.ENERGY);
                ports.spend(1024);
                owner.recordControlProgress(++elapsed, duration());
                owner.setChanged();
            }
            if (elapsed >= duration() && !energy.refund) change(Phase.IDLE);
            return true;
        }
        boolean internal = rules.onboard && energy.capacity > 0;
        if (phase == Phase.IDLE && energy.charge(ports, !internal && peer != null)) owner.setChanged();
        if (peer == null) return stop(Hold.DISCONNECTED);
        if (other == null || !level.shouldTickBlocksAt(other.pos())) return stop(Hold.OFFLINE);
        if (!other.ready(level)) return stop(other.ports == null ? Hold.OFFLINE : Hold.REMOTE);
        if (other.owner.droneBlocked()) return stop(Hold.SIGNAL);
        if (phase == Phase.UNLOAD) {
            long count = cargo.itemCount + cargo.fluidCount;
            long before = energy.shipment;
            cargo.unload(other.ports);
            energy.transfer(other.ports, false);
            if (count != cargo.itemCount + cargo.fluidCount || before != energy.shipment) owner.setChanged();
            var mode = rules.remainder(null, null);
            if (energy.shipment > 0) {
                // A rated transfer may take multiple ticks even with space still available.
                if (before != energy.shipment) {
                    for (var outlet : other.ports.outlets) if (outlet.remainingCapacity() > 0) return true;
                }
                if (mode == DispatchRules.Remainder.WAIT) return stop(Hold.FULL);
            }
            if (!cargo.canReturn(rules)) return stop(Hold.FULL);
            cargo.separateReturns(rules, refund);
            energy.refund = energy.shipment > 0 && mode == DispatchRules.Remainder.RETURN;
            change(Phase.RETURN_LIFT);
        }
        if (phase == Phase.IDLE && (!open(level, false) || !other.open(level, true))) return stop(Hold.SKY);
        if ((phase == Phase.LIFT || phase == Phase.DOCK) && !open(level, false)
                || (phase == Phase.LAND || phase == Phase.RETURN_LIFT) && !other.open(level, true))
            return stop(Hold.SKY);
        if (phase == Phase.IDLE) {
            if (!internal && !ports.enough(DroneEnergy.FLIGHT_COST)) return stop(Hold.ENERGY);
            long available = energy.deliverable(travel, internal);
            if (available < 0) return stop(Hold.RESERVE);
            long delivery = cargo.load(ports, available);
            if (delivery < 0) return stop(energy.stored < energy.capacity ? Hold.BATTERY : Hold.FILTER);
            energy.onboard = internal;
            energy.shipment = delivery;
            change(Phase.LIFT);
        }
        if (energy.onboard) {
            if (energy.stored - energy.shipment < DroneEnergy.FLIGHT_COST) return stop(Hold.ENERGY);
            energy.stored -= DroneEnergy.FLIGHT_COST;
        } else {
            if (!ports.enough(DroneEnergy.FLIGHT_COST)) return stop(Hold.ENERGY);
            ports.spend(DroneEnergy.FLIGHT_COST);
        }
        step(switch (phase) {
            case LIFT -> Phase.OUTBOUND;
            case OUTBOUND -> Phase.LAND;
            case LAND -> Phase.UNLOAD;
            case RETURN_LIFT -> Phase.INBOUND;
            case INBOUND -> Phase.DOCK;
            case DOCK -> Phase.CHARGE;
            default -> throw new IllegalStateException("Not flying: " + phase);
        });
        return true;
    }

    private int duration() {
        if (phase.transit()) return travel;
        return phase == Phase.IDLE || phase == Phase.UNLOAD ? 0 : 100;
    }
    private void step(Phase next) {
        owner.recordControlProgress(++elapsed, duration());
        if (elapsed >= duration()) change(next);
        else owner.setChanged();
    }
    private void change(Phase next) {
        if (next == Phase.CHARGE && phase == Phase.DOCK) {
            energy.onboard = false;
            if (!energy.refund) energy.shipment = 0;
            if (ports != null && ports.config != null) energy.resize(ports.config.capacity());
        }
        phase = next;
        elapsed = 0;
        owner.setChanged();
    }

    private View snapshot() {
        return new View(phase, hold, elapsed, duration(), cargo.itemCount + refund.itemCount, cargo.fluidCount + refund.fluidCount,
                energy.stored, energy.capacity, energy.shipment, owner.getLevel().getGameTime());
    }
    private void sync() {
        owner.setChanged();
        var state = owner.getBlockState();
        owner.getLevel().sendBlockUpdated(pos(), state, state, Block.UPDATE_CLIENTS);
    }

    public CompoundTag save(HolderLookup.Provider provider) {
        var tag = new CompoundTag();
        tag.putUUID("Id", id);
        if (peer != null) {
            tag.putLong("Peer", peer.asLong());
            tag.putUUID("PeerId", peerId);
        }
        tag.putString("Phase", phase.name());
        tag.putInt("Elapsed", elapsed);
        cargo.save(tag, provider);
        if (!refund.empty()) {
            var returning = new CompoundTag();
            refund.save(returning, provider);
            tag.put("Refund", returning);
        }
        energy.save(tag);
        return tag;
    }
    public void read(CompoundTag tag, HolderLookup.Provider provider) {
        id = tag.getUUID("Id");
        peer = tag.hasUUID("PeerId") ? BlockPos.of(tag.getLong("Peer")) : null;
        peerId = peer == null ? null : tag.getUUID("PeerId");
        checkBroken = peer != null;
        travel = peer == null ? 0 : Math.max(1, (int)Math.ceil(Math.sqrt(pos().distSqr(peer)) * 20 / 16));
        phase = Phase.valueOf(tag.getString("Phase"));
        elapsed = Math.max(0, tag.getInt("Elapsed"));
        cargo = DroneCargo.read(tag, provider);
        refund = DroneCargo.read(tag.getCompound("Refund"), provider);
        energy.read(tag);
        ports = null;
        local = incoming = View.OFF;
    }

    // Client packets contain counts and pose timing only. Never send the cargo NBT.
    public CompoundTag viewTag() {
        var tag = new CompoundTag();
        if (peer != null) tag.putLong("Peer", peer.asLong());
        tag.put("Own", local.tag());
        tag.put("Visitor", incoming.tag());
        return tag;
    }
    public void readView(CompoundTag tag) {
        peer = tag.contains("Peer") ? BlockPos.of(tag.getLong("Peer")) : null;
        var own = View.read(tag.getCompound("Own"));
        var visitor = View.read(tag.getCompound("Visitor"));
        if (own.phase() == Phase.LIFT && local.phase() != Phase.LIFT)
            loadedAt = own.at() - own.elapsed();
        if (visitor.phase() == Phase.RETURN_LIFT && incoming.phase() != Phase.RETURN_LIFT)
            unloadedAt = visitor.at() - visitor.elapsed();
        local = own;
        incoming = visitor;
    }
}
