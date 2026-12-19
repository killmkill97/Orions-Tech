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
    boolean enabled = true;
    boolean cleanup = true;
    final Set<String> blocked = new HashSet<>();

    public MissionStation(BlockPos pos, BlockState state) {
        super(NFContent.MISSION_STATION_ENTITY.get(), pos, state);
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
        // A single stable coordinator per connected component, even with multiple ticking stations.
        var owner = coordinator(server, net);
        if (owner != null) owner.run(server, net);
    }

    static MissionStation coordinator(ServerLevel server, SNet net) {
        for (var pos : net.stations) {
            if (server.hasChunkAt(pos) && server.getBlockEntity(pos) instanceof MissionStation station && station.enabled) return station;
        }
        return null;
    }

    static List<ObservatoryBlockEntity> observatories(ServerLevel server, SNet net) {
        var result = new ArrayList<ObservatoryBlockEntity>();
        for (var pos : net.observatories) {
            if (server.hasChunkAt(pos) && server.getBlockEntity(pos) instanceof ObservatoryBlockEntity obs) result.add(obs);
        }
        return result;
    }

    static List<AsteroidBelt.Body> localBodies(AsteroidBelt belt, List<ObservatoryBlockEntity> observatories) {
        var sources = new HashSet<UUID>();
        for (var obs : observatories) if (obs.availableForMissions()) sources.add(obs.discoverySource());
        var result = new ArrayList<AsteroidBelt.Body>();
        if (!sources.isEmpty()) {
            for (var body : belt.bodies()) if (sources.contains(body.observatory())) result.add(body);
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
        var eligible = new ArrayList<UUID>();
        for (var body : localBodies(belt, scopes)) {
            if (body.exhausted()) {
                if (cleanup) belt.delete(body.id());
            } else if (body.scanned() && !blocked.contains(body.type().id())) {
                eligible.add(body.id());
            }
        }
        for (var obs : scopes) obs.requestSurvey(belt);
        if (eligible.isEmpty() || net.assemblers.isEmpty()) return;

        var assigned = belt.assigned();
        var free = new ArrayDeque<UUID>();
        for (var id : eligible) if (!assigned.contains(id)) free.addLast(id);
        if (policy == Policy.SINGLE && free.isEmpty()) return;
        int extra = 0;
        for (var dock : fleet(level, net)) {
            var rocket = dock.rocket();
            if (rocket == null || !"ready".equals(rocket.dispatchStatus())) continue;
            UUID target;
            if (policy == Policy.FOCUS) target = eligible.getFirst();
            else if (!free.isEmpty()) target = free.getFirst();
            else if (policy == Policy.SINGLE) break;
            else target = eligible.get(extra++ % eligible.size());
            if (rocket.dispatch(target) && target.equals(free.peekFirst())) free.removeFirst();
        }
    }

    List<String> filters(AsteroidBelt belt) {
        var ids = new LinkedHashSet<>(AsteroidConfig.typeIds());
        for (var body : belt.bodies()) if (body.scanned()) ids.add(body.type().id());
        ids.addAll(new TreeSet<>(blocked));
        return List.copyOf(ids);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("Enabled", enabled);
        tag.putBoolean("Cleanup", cleanup);
        tag.putString("Policy", policy.name());
        var filters = new ListTag();
        for (String id : blocked) filters.add(StringTag.valueOf(id));
        tag.put("Blocked", filters);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        enabled = !tag.contains("Enabled") || tag.getBoolean("Enabled");
        cleanup = !tag.contains("Cleanup") || tag.getBoolean("Cleanup");
        for (var value : Policy.values()) if (value.name().equals(tag.getString("Policy"))) policy = value;
        blocked.clear();
        var filters = tag.getList("Blocked", Tag.TAG_STRING);
        for (int i = 0; i < filters.size(); i++) blocked.add(filters.getString(i));
    }
}
