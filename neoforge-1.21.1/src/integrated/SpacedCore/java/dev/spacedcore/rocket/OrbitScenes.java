package dev.spacedcore.rocket;

import dev.oriontech.neoforge.validation.SectionWatch;
import dev.oriontech.neoforge.validation.WatchedSection;
import dev.spacedcore.SpacedCore;
import dev.spacedcore.network.OrbitScenePayload;
import dev.spacedcore.network.OrbitScenePayload.Kind;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Short-lived, read-only station views. No chunk tickets, block entities or inventory data. */
@EventBusSubscriber(modid = SpacedCore.MOD_ID)
public final class OrbitScenes {
    public static final int RADIUS = 64;
    public static final int MAX_BLOCKS = 65_536;
    private static final Map<Key, View> VIEWS = new LinkedHashMap<>();
    private static int cursor;
    private record Key(UUID flight, boolean arrival) {}

    private OrbitScenes() {}

    public static void register(PayloadRegistrar registrar) { OrbitScenePayload.register(registrar); }

    public static void prepare(RocketEntity rocket, ServerLevel level, BlockPos center, boolean arrival) {
        if (rocket.flightId() == null || rocket.freight.active()) return;
        Key key = new Key(rocket.flightId(), arrival);
        View old = VIEWS.get(key);
        if (old != null && old.level == level && old.center.equals(center)) {
            old.addPassengers(rocket);
            return;
        }
        if (old != null) old.close();
        View view = new View(key, level, center.immutable());
        view.addPassengers(rocket);
        VIEWS.put(key, view);
    }

    public static void depart(RocketEntity rocket) { transfer(rocket, false); }
    public static void arrive(RocketEntity rocket) { transfer(rocket, true); }

    /** Recreate only the part still visible after a passenger reconnect or a server restart. */
    public static void reboard(RocketEntity rocket, ServerPlayer player) {
        if (rocket.flightId() == null || !(rocket.level() instanceof ServerLevel source)) return;
        var route = rocket.spaceTravelRoute().orElse(null);
        if (route == null) return;
        double progress = rocket.spaceTravelProgress(0);
        boolean coasting = rocket.guidanceStage() == 6;
        for (boolean arrival : new boolean[]{false, true}) {
            if (arrival) {
                if (!rocket.arrivingInOrbit() || !coasting || (1 - progress) * rocket.spaceTravelDurationTicks() > rocket.stationSceneTicks()) continue;
            } else if (!rocket.departingOrbit() || rocket.guidanceStage() != 1
                    && !(coasting && progress <= 0.5 && progress * rocket.spaceTravelDurationTicks() < rocket.stationSceneTicks())) continue;
            var endpoint = arrival ? route.destination() : route.origin();
            var level = source.getServer().getLevel(endpoint.dimension());
            if (level == null) continue;
            prepare(rocket, level, BlockPos.containing(rocket.orbitDock(arrival)).below(), arrival);
            View view = VIEWS.get(new Key(rocket.flightId(), arrival));
            view.listeners.put(player.getUUID(), new LinkedHashSet<>(view.sections.keySet()));
        }
    }

    private static void transfer(RocketEntity rocket, boolean arrival) {
        UUID flight = rocket.flightId();
        if (flight == null) return;
        var payload = new OrbitScenePayload(flight, Kind.TRANSFER, arrival,
                rocket.level().dimension().location(), rocket.blockPosition());
        for (var passenger : rocket.getPassengers()) {
            if (passenger instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, payload);
        }
        View view = VIEWS.get(new Key(flight, arrival));
        if (view == null) return;
        view.addPassengers(rocket);
        view.beacon(rocket);
        if (arrival) {
            view.close();
            VIEWS.remove(view.key);
        }
    }

    public static void finish(RocketEntity rocket) {
        UUID flight = rocket.flightId();
        if (flight == null) return;
        for (boolean arrival : new boolean[]{false, true}) {
            View view = VIEWS.remove(new Key(flight, arrival));
            if (view != null) view.close();
        }
        var end = new OrbitScenePayload(flight, Kind.END, false, rocket.level().dimension().location(), rocket.blockPosition());
        for (var passenger : rocket.getPassengers()) {
            if (passenger instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, end);
        }
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        VIEWS.values().forEach(View::close);
        VIEWS.clear();
        cursor = 0;
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        if (VIEWS.isEmpty()) return;
        var views = new ArrayList<>(VIEWS.values());
        int reads = 16, packets = 10, scans = 4;
        for (int i = 0; i < views.size(); i++) {
            View view = views.get((cursor + i) % views.size());
            var rocket = view.activeRocket();
            if (rocket == null) {
                if (++view.idle > 600) {
                    view.close();
                    VIEWS.remove(view.key);
                }
                continue;
            }
            if (!view.key.arrival && rocket.guidanceStage() == 6 && (rocket.spaceTravelProgress(0) > 0.5
                    || rocket.spaceTravelProgress(0) * rocket.spaceTravelDurationTicks() >= rocket.stationSceneTicks())) {
                view.close();
                VIEWS.remove(view.key);
                continue;
            }
            view.idle = 0;
            if (view.key.arrival && (1 - rocket.spaceTravelProgress(0)) * rocket.spaceTravelDurationTicks() <= 40) {
                view.beacon(rocket);
            }
            if (scans > 0) scans -= view.scanSavedChunks(scans);
            if (reads > 0) reads -= view.capture(Math.min(8, reads));
            if (packets > 0) packets -= view.flush(packets);
        }
        cursor = (cursor + 1) % views.size();
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        for (View view : VIEWS.values()) {
            var pending = view.listeners.get(player.getUUID());
            if (pending != null) pending.addAll(view.sections.keySet());
        }
    }

    @SubscribeEvent
    public static void loaded(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread() || VIEWS.isEmpty()) return;
        var pos = event.getChunk().getPos();
        for (View view : VIEWS.values()) {
            if (view.level == level && view.initialized && Math.abs(pos.x - (view.center.getX() >> 4)) <= 4
                    && Math.abs(pos.z - (view.center.getZ() >> 4)) <= 4) {
                for (int y = view.minY; y <= view.maxY; y++) view.dirty.add(SectionPos.asLong(pos.x, y, pos.z));
            }
        }
    }

    @SubscribeEvent
    public static void unloaded(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread() || VIEWS.isEmpty()) return;
        var pos = event.getChunk().getPos();
        for (View view : VIEWS.values()) {
            if (view.level != level || !view.initialized) continue;
            for (int y = view.minY; y <= view.maxY; y++) {
                long key = SectionPos.asLong(pos.x, y, pos.z);
                WatchedSection watch = view.watched.remove(key);
                if (watch != null) watch.unsubscribe(view);
            }
        }
    }

    private static final class View implements SectionWatch.Subscriber {
        static final com.mojang.serialization.Codec<PalettedContainer<BlockState>> PALETTE =
                PalettedContainer.codecRW(Block.BLOCK_STATE_REGISTRY, BlockState.CODEC,
                        PalettedContainer.Strategy.SECTION_STATES, Blocks.AIR.defaultBlockState());
        final Key key;
        final ServerLevel level;
        final BlockPos center;
        final int minY, maxY;
        final Map<Long, WatchedSection> watched = new HashMap<>();
        final LinkedHashSet<Long> dirty = new LinkedHashSet<>();
        final Map<Long, OrbitScenePayload> sections = new LinkedHashMap<>();
        final Map<UUID, LinkedHashSet<Long>> listeners = new HashMap<>();
        final LinkedHashSet<ChunkPos> missing = new LinkedHashSet<>();
        final Map<ChunkPos, CompletableFuture<Tag>> scanning = new HashMap<>();
        final Map<Long, CompoundTag> saved = new HashMap<>();
        final short[] positions = new short[4096];
        final int[] states = new int[4096];
        int count, idle;
        boolean initialized, beaconSent;

        View(Key key, ServerLevel level, BlockPos center) {
            this.key = key;
            this.level = level;
            this.center = center;
            minY = Math.max(level.getMinSection(), (center.getY() - RADIUS) >> 4);
            maxY = Math.min(level.getMaxSection() - 1, (center.getY() + RADIUS) >> 4);
        }

        void addPassengers(RocketEntity rocket) {
            for (var passenger : rocket.getPassengers()) {
                if (passenger instanceof ServerPlayer player) {
                    listeners.computeIfAbsent(player.getUUID(), ignored -> new LinkedHashSet<>(sections.keySet()));
                }
            }
        }

        void beacon(RocketEntity rocket) {
            if (beaconSent) return;
            beaconSent = true;
            BlockPos entry = key.arrival ? BlockPos.containing(rocket.orbitDock(true).add(rocket.stationApproachOffset(0))) : center;
            var glow = new OrbitScenePayload(key.flight, Kind.BEACON, key.arrival, level.dimension().location(), entry);
            for (var player : level.players()) {
                if (player.getVehicle() != rocket && center.distToCenterSqr(player.position()) < 320 * 320) {
                    PacketDistributor.sendToPlayer(player, glow);
                }
            }
        }

        RocketEntity activeRocket() {
            for (UUID id : listeners.keySet()) {
                var player = level.getServer().getPlayerList().getPlayer(id);
                if (player != null && player.getVehicle() instanceof RocketEntity rocket && key.flight.equals(rocket.flightId())) {
                    return rocket;
                }
            }
            return null;
        }

        void enqueueSections() {
            List<SectionPos> positions = new ArrayList<>();
            for (int x = (center.getX() - RADIUS) >> 4; x <= (center.getX() + RADIUS) >> 4; x++) {
                for (int z = (center.getZ() - RADIUS) >> 4; z <= (center.getZ() + RADIUS) >> 4; z++) {
                    for (int y = minY; y <= maxY; y++) positions.add(SectionPos.of(x, y, z));
                }
            }
            positions.sort(Comparator.comparingDouble(pos -> pos.center().distSqr(center)));
            for (SectionPos pos : positions) dirty.add(pos.asLong());
            initialized = true;
        }

        @Override public void changed(long section, int local, boolean entityOnly) {
            if (!entityOnly) dirty.add(section);
        }

        @Override public void invalidateSection(long section) { dirty.add(section); }

        // Read only the palettes of unloaded station outskirts. Never generate terrain, tick
        // distant machines, deserialize block entities, or wait for region I/O on the server.
        int scanSavedChunks(int budget) {
            var iterator = scanning.entrySet().iterator();
            while (iterator.hasNext()) {
                var entry = iterator.next();
                if (!entry.getValue().isDone()) continue;
                ChunkPos pos = entry.getKey();
                Tag result = entry.getValue().getNow(null);
                iterator.remove();
                if (level.getChunkSource().getChunkNow(pos.x, pos.z) != null) continue;
                if (!(result instanceof CompoundTag tag)) continue;
                for (var field : tag.getList("sections", Tag.TAG_COMPOUND)) {
                    CompoundTag data = (CompoundTag)field;
                    int y = data.getByte("Y");
                    if (y < minY || y > maxY || !data.contains("block_states", Tag.TAG_COMPOUND)) continue;
                    long key = SectionPos.asLong(pos.x, y, pos.z);
                    if (watched.containsKey(key)) continue;
                    CompoundTag palette = data.getCompound("block_states");
                    var entries = palette.getList("palette", Tag.TAG_COMPOUND);
                    if (entries.size() == 1 && entries.getCompound(0).getString("Name").equals("minecraft:air")) continue;
                    saved.put(key, palette);
                    dirty.add(key);
                }
            }
            int reads = 0;
            while (reads < budget && !missing.isEmpty() && scanning.size() < 4 && count < MAX_BLOCKS) {
                ChunkPos pos = missing.removeFirst();
                if (level.getChunkSource().getChunkNow(pos.x, pos.z) != null) continue;
                var selector = new CollectFields(new FieldSelector(ListTag.TYPE, "sections"));
                scanning.put(pos, level.getChunkSource().chunkScanner().scanChunk(pos, selector)
                        .handle((result, error) -> error == null ? selector.getResult() : null));
                reads++;
            }
            return reads;
        }

        int capture(int limit) {
            if (!initialized) enqueueSections();
            int reads = 0;
            // Empty sections are cheap. Limit misses as well as palette reads during simultaneous launches.
            for (int tries = 0; tries < 96 && reads < limit && !dirty.isEmpty(); tries++) {
                long section = dirty.removeFirst();
                int x = SectionPos.x(section), y = SectionPos.y(section), z = SectionPos.z(section);
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                var palette = saved.remove(section);
                PalettedContainer<BlockState> blocks = null;
                if (chunk != null) {
                    var cells = chunk.getSection(chunk.getSectionIndexFromSectionY(y));
                    var previous = watched.put(section, (WatchedSection) cells);
                    if (previous != cells) {
                        if (previous != null) previous.unsubscribe(this);
                        ((WatchedSection) cells).subscribe(section, this);
                    }
                    if (!cells.hasOnlyAir()) blocks = cells.getStates();
                } else if (palette != null) {
                    blocks = PALETTE.parse(NbtOps.INSTANCE, palette).result().orElse(null);
                } else {
                    if (y == center.getY() >> 4 && !watched.containsKey(section)) {
                        missing.add(new ChunkPos(x, z));
                    }
                    continue;
                }
                var old = sections.get(section);
                int oldSize = old == null ? 0 : old.positions().length;
                int room = MAX_BLOCKS - count + oldSize;
                int n = 0;
                if (room > 0 && blocks != null) {
                    reads++;
                    int dx = (x << 4) - center.getX(), dy = (y << 4) - center.getY(), dz = (z << 4) - center.getZ();
                    for (int i = 0; i < 4096 && n < room; i++) {
                        int lx = i & 15, ly = i >> 8, lz = (i >> 4) & 15;
                        var state = blocks.get(lx, ly, lz);
                        if (state.isAir() || Math.abs(lx + dx) > RADIUS || Math.abs(ly + dy) > RADIUS
                                || Math.abs(lz + dz) > RADIUS) continue;
                        states[n] = Block.getId(state);
                        positions[n++] = (short) i;
                    }
                }
                if (n == 0 && old == null) continue;
                if (old != null && oldSize == n && Arrays.equals(states, 0, n, old.states(), 0, n)
                        && Arrays.equals(positions, 0, n, old.positions(), 0, n)) continue;
                count += n - oldSize;
                if (n > 0) {
                    sections.put(section, new OrbitScenePayload(key.flight, Kind.SECTION, key.arrival,
                            level.dimension().location(), center, section, Arrays.copyOf(positions,n), Arrays.copyOf(states,n)));
                } else sections.remove(section);
                for (var pending : listeners.values()) pending.add(section);
            }
            return reads;
        }

        int flush(int budget) {
            int packets = 0;
            for (var listener : listeners.entrySet()) {
                var pending = listener.getValue();
                if (pending.isEmpty()) continue;
                var player = level.getServer().getPlayerList().getPlayer(listener.getKey());
                if (player == null || !(player.getVehicle() instanceof RocketEntity rocket) || !key.flight.equals(rocket.flightId())) continue;
                for (int i = 0; i < 3 && packets < budget && !pending.isEmpty(); i++) {
                    long section = pending.removeFirst();
                    var data = sections.get(section);
                    if (data == null) data = new OrbitScenePayload(key.flight, Kind.SECTION, key.arrival,
                            level.dimension().location(), center, section, new short[0], new int[0]);
                    PacketDistributor.sendToPlayer(player, data);
                    packets++;
                }
                if (packets == budget) break;
            }
            return packets;
        }

        void close() {
            for (var field : watched.values()) field.unsubscribe(this);
            watched.clear();
            dirty.clear();
            sections.clear();
            listeners.clear();
            scanning.clear();
            missing.clear();
            saved.clear();
        }
    }
}
