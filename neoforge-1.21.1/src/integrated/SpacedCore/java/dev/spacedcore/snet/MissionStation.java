package dev.spacedcore.snet;

import dev.spacedcore.block.entity.ObservatoryBlockEntity;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.rocket.RocketEntity;
import dev.spacedcore.rocket.RocketFacilityBlockEntity;
import dev.spacedcore.rocket.RocketStructure;
import dev.spacedcore.space.AsteroidBelt;
import dev.spacedcore.space.AsteroidConfig;
import dev.spacedcore.space.SpaceSavedData;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class MissionStation extends BlockEntity implements MenuProvider {
    enum Policy { SINGLE, DISTRIBUTE, FOCUS }
    Policy policy = Policy.DISTRIBUTE;
    public boolean enabled = true, force;
    public int priority;
    int scanLimit;
    public final Logistics logistics;
    boolean cleanup = true;
    final Set<String> blocked = new HashSet<>();

    public MissionStation(BlockPos pos, BlockState state) {
        super(NFContent.MISSION_STATION_ENTITY.get(), pos, state);
        logistics = state.is(NFContent.LOGISTICS_STATION.get()) ? new Logistics(this) : null;
    }

    @Override public void onLoad() {
        super.onLoad();
        SNet.changed(level, worldPosition);
    }

    @Override public void setRemoved() {
        SNet.changed(level, worldPosition);
        super.setRemoved();
    }

    @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }
    @Override public MissionMenu createMenu(int id, Inventory inventory, Player player) {
        return new MissionMenu(id, inventory, this);
    }

    static void tick(Level level, BlockPos pos, BlockState state, MissionStation station) {
        if (!station.enabled || !(level instanceof ServerLevel server) || level.getGameTime() % 20 != 0) return;
        var net = SNet.at(server, pos);
        if (net.lastRun == level.getGameTime()) return;
        net.lastRun = level.getGameTime();
        var stations = ordered(server, net);
        for (var owner : stations) {
            if (owner.logistics == null) owner.run(server, net);
            else owner.logistics.run(server, net);
        }
    }

    static List<MissionStation> ordered(ServerLevel server, SNet net) {
        var result = new ArrayList<MissionStation>();
        for (var pos : net.stations) {
            if (server.hasChunkAt(pos) && server.getBlockEntity(pos) instanceof MissionStation station && station.enabled)
                result.add(station);
        }
        result.sort(Comparator.comparingInt((MissionStation m) -> m.priority).reversed().thenComparing(MissionStation::getBlockPos));
        return result;
    }

    static List<ObservatoryBlockEntity> observatories(ServerLevel server, SNet net) {
        var result = new ArrayList<ObservatoryBlockEntity>();
        for (var pos : net.observatories) {
            if (server.hasChunkAt(pos) && server.getBlockEntity(pos) instanceof ObservatoryBlockEntity obs) result.add(obs);
        }
        return result;
    }

    record Dock(BlockPos pos, String name, RocketEntity rocket) { }

    static List<Dock> fleet(ServerLevel level, SNet net) {
        var result = new ArrayList<Dock>();
        var pads = new HashSet<RocketStructure.Pad>();
        for (var pos : net.assemblers) {
            if (!level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof RocketFacilityBlockEntity facility)) continue;
            var pad = RocketStructure.findPad(level, pos, false).pad();
            RocketEntity rocket = null;
            if (pad != null) {
                if (!pads.add(pad)) continue;
                rocket = RocketStructure.orbitalFlight(level, pad);
                if (rocket == null) {
                    for (var candidate : level.getEntitiesOfClass(RocketEntity.class, pad.bounds(4))) {
                        if (candidate.dockedAt(pad)) {
                            rocket = candidate;
                            break;
                        }
                    }
                }
            }
            result.add(new Dock(pos, facility.stationName(), rocket));
        }
        return result;
    }

    private void run(ServerLevel level, SNet net) {
        if (net.observatories.isEmpty()) return;
        var belt = SpaceSavedData.asteroidBelt(level);
        var scopes = observatories(level, net);
        if (scopes.stream().noneMatch(ObservatoryBlockEntity::availableForMissions)) return;
        var eligible = new ArrayList<UUID>();
        for (var body : List.copyOf(belt.bodies())) {
            if (body.exhausted()) {
                if (cleanup) belt.delete(body.id());
            } else if (body.scanned() && !blocked.contains(body.type().id())) {
                eligible.add(body.id());
            }
        }
        for (var obs : scopes) obs.requestSurvey(belt, scanLimit);
        if (eligible.isEmpty() || net.assemblers.isEmpty()) return;

        var assigned = belt.assigned();
        var free = new ArrayDeque<UUID>();
        for (var id : eligible) if (!assigned.contains(id)) free.addLast(id);
        if (policy == Policy.SINGLE && free.isEmpty()) return;
        int extra = 0;
        for (var dock : fleet(level, net)) {
            var rocket = dock.rocket();
            if (rocket == null || !"ready".equals(rocket.dispatchStatus(force))) continue;
            UUID target;
            if (policy == Policy.FOCUS) target = eligible.getFirst();
            else if (!free.isEmpty()) target = free.getFirst();
            else if (policy == Policy.SINGLE) break;
            else target = eligible.get(extra++ % eligible.size());
            if (rocket.dispatch(target, force) && target.equals(free.peekFirst())) free.removeFirst();
        }
    }

    List<String> filters(AsteroidBelt belt) {
        var ids = new LinkedHashSet<>(AsteroidConfig.typeIds());
        for (var body : belt.bodies()) if (body.scanned()) ids.add(body.type().id());
        // A filter is only relevant while its type is discoverable or still present in this world.
        return List.copyOf(ids);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("Enabled", enabled);
        tag.putBoolean("Force", force);
        tag.putInt("Priority", priority);
        tag.putInt("ScanLimit", scanLimit);
        if (logistics != null) logistics.save(tag, registries);
        tag.putBoolean("Cleanup", cleanup);
        tag.putString("Policy", policy.name());
        var filters = new ListTag();
        for (String id : blocked) filters.add(StringTag.valueOf(id));
        tag.put("Blocked", filters);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        enabled = !tag.contains("Enabled") || tag.getBoolean("Enabled");
        force = tag.getBoolean("Force");
        priority = Math.clamp(tag.getInt("Priority"), -999, 999);
        scanLimit = Math.clamp(tag.getInt("ScanLimit"), 0, 1024);
        if (logistics != null) logistics.load(tag, registries);
        cleanup = !tag.contains("Cleanup") || tag.getBoolean("Cleanup");
        for (var value : Policy.values()) if (value.name().equals(tag.getString("Policy"))) policy = value;
        blocked.clear();
        var filters = tag.getList("Blocked", Tag.TAG_STRING);
        for (int i = 0; i < filters.size(); i++) blocked.add(filters.getString(i));
    }
}
