package dev.spacedcore.rocket;

import dev.spacedcore.SpacedCore;
import dev.spacedcore.space.DynamicPlanetDimensionManager;
import dev.spacedcore.space.OrbitDimensions;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** World-scoped directory. The rocket entity is the sole owner of all inventory and flight progress. */
@EventBusSubscriber(modid = SpacedCore.MOD_ID)
public final class OrbitalFlights extends SavedData {
    private static final Factory<OrbitalFlights> FACTORY = new Factory<>(OrbitalFlights::new, OrbitalFlights::load);
    private static final TicketType<UUID> APPROACH = TicketType.create("orionstech_orbit_approach", UUID::compareTo, 120);
    // Iteration order is persisted in the flight list. Move to the tail on arrival, not on retry.
    private final LinkedHashMap<UUID, Entry> flights = new LinkedHashMap<>();
    private final Map<GlobalPos, LinkedHashSet<UUID>> claims = new HashMap<>();
    private final Map<UUID, UUID> reconnect = new HashMap<>();

    private static final class Entry {
        final UUID rocket;
        final int lane;
        final Map<UUID, Boolean> crew = new HashMap<>();
        GlobalPos location, claim;
        boolean landed;
        boolean rescue;

        Entry(UUID rocket, int lane, GlobalPos location) {
            this.rocket = rocket;
            this.lane = lane;
            this.location = location;
        }
    }

    static OrbitalFlights get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "orionstech_orbital_flights");
    }

    int start(UUID id, RocketEntity rocket) {
        Set<Integer> used = new HashSet<>();
        for (Entry entry : flights.values()) if (!entry.landed) used.add(entry.lane);
        int lane = 1;
        while (used.contains(lane)) lane++;
        Entry entry = new Entry(rocket.getUUID(), lane, GlobalPos.of(rocket.level().dimension(), rocket.blockPosition()));
        for (var rider : rocket.getPassengers()) {
            if (rider instanceof ServerPlayer player) entry.crew.put(player.getUUID(), player.isNoGravity());
        }
        flights.put(id, entry);
        setDirty();
        return lane;
    }

    boolean hasSeat(UUID id, UUID rider) {
        var entry = flights.get(id);
        return entry != null && !entry.landed && entry.crew.containsKey(rider);
    }

    boolean update(RocketEntity rocket, OrbitalFlight plan) {
        var entry = flights.get(plan.id());
        var location = GlobalPos.of(rocket.level().dimension(), rocket.blockPosition());
        if (entry == null) {
            entry = new Entry(rocket.getUUID(), plan.lane(), location);
            flights.put(plan.id(), entry);
            setDirty();
        }
        if (!location.equals(entry.location)) {
            entry.location = location;
            setDirty();
        }
        if (entry.crew.isEmpty()) return true;
        for (var rider : rocket.getPassengers()) if (entry.crew.containsKey(rider.getUUID())) return true;
        return false;
    }

    static void prepare(ServerLevel level, GlobalPos pos, UUID id) {
        level.getChunkSource().addRegionTicket(APPROACH, new ChunkPos(pos.pos()), 2, id);
    }

    boolean claim(UUID id, GlobalPos dock) {
        var entry = flights.get(id);
        if (entry == null || entry.landed) return false;
        if (!dock.equals(entry.claim)) {
            release(id);
            claims.computeIfAbsent(dock, ignored -> new LinkedHashSet<>()).add(id);
            entry.claim = dock;
            flights.putLast(id, entry);
            setDirty();
        }
        return id.equals(claims.get(dock).getFirst());
    }

    void release(UUID id) {
        Entry entry = flights.get(id);
        if (entry != null && entry.claim != null) {
            var queue = claims.get(entry.claim);
            if (queue != null && queue.remove(id) && queue.isEmpty()) claims.remove(entry.claim);
            entry.claim = null;
            setDirty();
        }
    }

    @SubscribeEvent
    public static void preventVehicleSwitch(EntityMountEvent event) {
        if (event.isMounting() && event.getEntityMounting() instanceof ServerPlayer player
                && player.getVehicle() instanceof RocketEntity rocket && rocket.passengerLocked()
                && event.getEntityBeingMounted() != rocket) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void protectCrashPassengers(ExplosionEvent.Detonate event) {
        if (event.getExplosion().getDirectSourceEntity() instanceof RocketEntity rocket) {
            event.getAffectedEntities().removeIf(e -> e instanceof ServerPlayer && rocket.hasPassenger(e));
        }
    }

    private static void returnToEarth(MinecraftServer server, Entry entry) {
        entry.landed = true;
        entry.rescue = true;
        // Resolve the ground height only after the destination chunk is loaded.
        entry.location = GlobalPos.of(server.overworld().dimension(), BlockPos.ZERO);
    }

    // Reuse the persistent touchdown queue so offline crew and riders between dimensions
    // are recovered too. Teleport only after the old vehicle has released its passengers.
    void rescue(MinecraftServer server, RocketEntity rocket) {
        UUID id = rocket.flightId() == null ? UUID.randomUUID() : rocket.flightId();
        release(id);
        var entry = flights.get(id);
        if (entry == null) entry = new Entry(rocket.getUUID(), 0, GlobalPos.of(rocket.level().dimension(), rocket.blockPosition()));
        for (var rider : rocket.getPassengers()) {
            if (rider instanceof ServerPlayer player) entry.crew.putIfAbsent(player.getUUID(), player.isNoGravity());
        }
        if (entry.crew.isEmpty()) {
            flights.remove(id);
        } else {
            returnToEarth(server, entry);
            flights.put(id, entry);
            for (UUID rider : entry.crew.keySet()) {
                var player = server.getPlayerList().getPlayer(rider);
                if (player == null) continue;
                player.setNoGravity(true);
                player.resetFallDistance();
                player.setDeltaMovement(Vec3.ZERO);
                reconnect.put(rider, id);
            }
        }
        setDirty();
    }

    void finish(UUID id, RocketEntity rocket) {
        release(id);
        var entry = flights.get(id);
        if (entry == null) return;
        var center = rocket.renderCenter();
        entry.location = GlobalPos.of(rocket.level().dimension(), BlockPos.containing(
                rocket.getX() + center.x, rocket.getBoundingBox().minY, rocket.getZ() + center.z));
        entry.landed = true;
        for (var rider : rocket.getPassengers()) {
            Boolean gravity = entry.crew.remove(rider.getUUID());
            if (gravity != null) rider.setNoGravity(gravity);
            reconnect.remove(rider.getUUID(), id);
        }
        if (entry.crew.isEmpty()) flights.remove(id);
        setDirty();
    }

    private static ServerLevel restore(MinecraftServer server, Entry e) {
        var key = e.location.dimension();
        var level = key.equals(DynamicPlanetDimensionManager.spaceTravelDimensionKey())
                ? DynamicPlanetDimensionManager.ensureSpaceTravelLevel(server) : OrbitDimensions.ensure(server, key);
        if (level != null) prepare(level, e.location, e.rocket);
        return level;
    }

    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        var server = event.getServer();
        for (Entry e : get(server).flights.values()) {
            if (!e.landed && e.crew.isEmpty()) restore(server, e);
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var data = get(player.serverLevel().getServer());
        data.reconnect.remove(player.getUUID());
        for (Entry entry : data.flights.values()) {
            Boolean gravity = entry.crew.get(player.getUUID());
            if (gravity == null) continue;
            if (player.getVehicle() instanceof RocketEntity rocket && rocket.getUUID().equals(entry.rocket)) {
                player.stopRiding();
                rocket.pauseIfEmpty();
            }
            player.setNoGravity(gravity);
            player.resetFallDistance();
            break;
        }
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var server = player.serverLevel().getServer();
        var data = get(server);
        for (var pair : data.flights.entrySet()) {
            var entry = pair.getValue();
            if (!entry.crew.containsKey(player.getUUID())) continue;
            restore(server, entry);
            data.reconnect.put(player.getUUID(), pair.getKey());
            player.setNoGravity(true);
            player.resetFallDistance();
            break;
        }
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        if (server.getTickCount() % 5 != 0) return;
        var data = get(server);
        if (data.reconnect.isEmpty()) return;
        data.reconnect.entrySet().removeIf(pair -> data.rejoin(server, pair.getKey(), pair.getValue()));
    }

    private boolean rejoin(MinecraftServer server, UUID playerId, UUID flightId) {
        var player = server.getPlayerList().getPlayer(playerId);
        var entry = flights.get(flightId);
        if (player == null || entry == null) return true;
        if (!player.isAlive() || player.isChangingDimension()) return false;
        var level = server.getLevel(entry.location.dimension());
        if (level == null) level = restore(server, entry);
        if (level == null) {
            release(flightId);
            OrbitalStations.cancel(server, flightId);
            returnToEarth(server, entry);
            setDirty();
            return false;
        }
        var pos = entry.location.pos();
        prepare(level, entry.location, entry.rocket);
        if (!level.areEntitiesLoaded(new ChunkPos(pos).toLong())) return false;
        var entity = level.getEntity(entry.rocket);
        if (!entry.landed && entity instanceof RocketEntity rocket && flightId.equals(rocket.flightId())) {
            if (rocket.transferPending()) return false;
            if (player.getVehicle() == rocket) return true;
            if (player.teleportTo(level, rocket.getX(), rocket.getY(), rocket.getZ(), Set.of(), player.getYRot(), player.getXRot())) {
                rocket.reboard(player, entry.crew.getOrDefault(playerId, false));
                return true;
            }
            return false;
        }
        // A passenger who was offline for touchdown returns to that dock, even if the rocket left again.
        if (!entry.landed && !level.isPositionEntityTicking(pos)) return false;
        if (!entry.landed) {
            release(flightId);
            OrbitalStations.cancel(server, flightId);
            returnToEarth(server, entry);
            setDirty();
            return false;
        }
        if (entry.rescue) {
            if (!level.hasChunkAt(pos)) return false;
            pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, BlockPos.ZERO);
            if (pos.getY() <= level.getMinBuildHeight()) pos = new BlockPos(0, level.getSeaLevel() + 1, 0);
        }
        if (!player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Set.of(),
                player.getYRot(), player.getXRot())) return false;
        player.setDeltaMovement(Vec3.ZERO);
        player.setNoGravity(entry.crew.getOrDefault(playerId, false));
        player.resetFallDistance();
        entry.crew.remove(playerId);
        if (entry.crew.isEmpty()) flights.remove(flightId);
        setDirty();
        return true;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        ListTag list = new ListTag();
        flights.forEach((id, entry) -> {
            CompoundTag row = new CompoundTag();
            row.putUUID("Id", id);
            row.putUUID("Rocket", entry.rocket);
            row.putInt("Lane", entry.lane);
            row.putBoolean("Landed", entry.landed);
            if (entry.rescue) row.putBoolean("Rescue", true);
            OrbitalFlight.put(row, "Location", entry.location);
            if (entry.claim != null) OrbitalFlight.put(row, "Claim", entry.claim);
            ListTag crew = new ListTag();
            entry.crew.forEach((player, gravity) -> {
                CompoundTag rider = new CompoundTag();
                rider.putUUID("Player", player);
                rider.putBoolean("NoGravity", gravity);
                crew.add(rider);
            });
            row.put("Crew", crew);
            list.add(row);
        });
        tag.put("Flights", list);
        return tag;
    }

    private static OrbitalFlights load(CompoundTag tag, HolderLookup.Provider lookup) {
        var data = new OrbitalFlights();
        for (Tag value : tag.getList("Flights", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) value;
            var location = OrbitalFlight.get(row, "Location");
            if (location == null || !row.hasUUID("Id") || !row.hasUUID("Rocket")) continue;
            var id = row.getUUID("Id");
            var entry = new Entry(row.getUUID("Rocket"), row.getInt("Lane"), location);
            entry.landed = row.getBoolean("Landed");
            entry.rescue = row.getBoolean("Rescue");
            entry.claim = OrbitalFlight.get(row, "Claim");
            if (entry.claim != null && !entry.landed) {
                data.claims.computeIfAbsent(entry.claim, ignored -> new LinkedHashSet<>()).add(id);
            }
            for (Tag passenger : row.getList("Crew", Tag.TAG_COMPOUND)) {
                var rider = (CompoundTag) passenger;
                if (rider.hasUUID("Player")) entry.crew.put(rider.getUUID("Player"), rider.getBoolean("NoGravity"));
            }
            data.flights.put(id, entry);
        }
        return data;
    }
}
