package dev.oriontech.neoforge.laser;

import dev.kmutliblock.block.entity.EnergyInputHatchBlockEntity;
import dev.kmutliblock.block.entity.EnergyOutputHatchBlockEntity;
import dev.oriontech.neoforge.substation.block.entity.SubstationControllerBlockEntity;
import dev.oriontech.neoforge.validation.ShadowValidation;
import dev.oriontech.neoforge.validation.WatchedSection;
import dev.oriontech.neoforge.validation.SectionWatch;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** World-thread only. Section callbacks only revoke and enqueue, never mutate their subscriber lists. */
@EventBusSubscriber(modid = "orionstech")
public final class LaserNetwork {
    private static final Map<ServerLevel, LaserNetwork> LEVELS = new IdentityHashMap<>();
    final ServerLevel level;
    final LinkedHashSet<LaserRoute.Ray> pending = new LinkedHashSet<>();
    final Long2ObjectOpenHashMap<LaserRoute> roots = new Long2ObjectOpenHashMap<>();
    final Long2ObjectOpenHashMap<EnergyInputHatchBlockEntity> collectors = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<Set<LaserRoute.Ray>> columns = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<Bucket> sections = new Long2ObjectOpenHashMap<>();

    private LaserNetwork(ServerLevel level) { this.level = level; }

    /** A collector can touch an existing ray from another section. Reuse the ray's own line index. */
    public static void collectorChanged(EnergyInputHatchBlockEntity hatch, boolean loaded) {
        if (!(hatch.getLevel() instanceof ServerLevel level) || ShadowValidation.DISABLED) return;
        var network = loaded ? LEVELS.computeIfAbsent(level, LaserNetwork::new) : LEVELS.get(level);
        if (network == null) return;
        var pos = hatch.getBlockPos();
        if (loaded) {
            if (network.collectors.put(pos.asLong(), hatch) == hatch) return;
        } else if (!network.collectors.remove(pos.asLong(), hatch)) return;
        for (var face : Direction.values()) {
            var next = pos.relative(face);
            long key = SectionPos.asLong(next);
            var bucket = network.sections.get(key);
            if (bucket != null) bucket.changed(key, (next.getX() & 15) | ((next.getZ() & 15) << 4)
                    | ((next.getY() & 15) << 8), true);
        }
    }

    public static void transmit(ServerLevel level, SubstationControllerBlockEntity station, EnergyOutputHatchBlockEntity port) {
        if (ShadowValidation.DISABLED || !port.isLaserOutput() || !station.isActiveTransformer()) return;
        var network = LEVELS.computeIfAbsent(level, LaserNetwork::new);
        long key = port.getBlockPos().asLong();
        var route = network.roots.get(key);
        Direction facing = port.getBlockState().getValue(BlockStateProperties.FACING);
        if (route == null || route.port != port || route.root.direction != facing) {
            if (route != null) route.close();
            route = new LaserRoute(network, port, facing);
            network.roots.put(key, route);
        }
        route.lastUsed = level.getGameTime();
        route.transfer(station);
    }

    static int line(Direction.Axis axis, int x, int y, int z) {
        return switch (axis) {
            case X -> ((y & 15) << 4) | (z & 15);
            case Y -> 256 | ((x & 15) << 4) | (z & 15);
            case Z -> 512 | ((x & 15) << 4) | (y & 15);
        };
    }

    /** One subscriber per occupied section. Only collinear intervals get a coordinate test. */
    final class Bucket implements SectionWatch.Subscriber {
        final WatchedSection field;
        final long key;
        final Int2ObjectOpenHashMap<ArrayList<LaserRoute.Ray>> lines = new Int2ObjectOpenHashMap<>();
        Bucket(WatchedSection field, long key) { this.field = field; this.key = key; field.subscribe(key, this); }
        @Override public void changed(long section, int local, boolean entityOnly) {
            int x = local & 15, y = local >>> 8, z = (local >>> 4) & 15;
            hit(line(Direction.Axis.X,x,y,z), SectionPos.sectionToBlockCoord(SectionPos.x(section)) + x);
            hit(line(Direction.Axis.Y,x,y,z), SectionPos.sectionToBlockCoord(SectionPos.y(section)) + y);
            hit(line(Direction.Axis.Z,x,y,z), SectionPos.sectionToBlockCoord(SectionPos.z(section)) + z);
        }
        void hit(int line, int coordinate) {
            var rays = lines.get(line);
            if (rays != null) for (int i = 0; i < rays.size(); i++) rays.get(i).changed(coordinate);
        }
        @Override public void invalidateSection(long section) {
            for (var rays : lines.values()) for (var ray : rays) ray.dirty();
        }
        void remove(LaserRoute.Ray ray) {
            var list = lines.get(ray.line);
            list.remove(ray);
            if (list.isEmpty()) lines.remove(ray.line);
            if (lines.isEmpty()) {
                field.unsubscribe(this);
                sections.remove(key, this);
            }
        }
    }

    void watchColumn(LaserRoute.Ray ray, long column) {
        if (ray.columns.add(column)) columns.computeIfAbsent(column, ignored -> new HashSet<>()).add(ray);
    }
    void watchSection(LaserRoute.Ray ray, LevelChunk chunk, BlockPos pos) {
        long key = SectionPos.asLong(pos);
        var field = (WatchedSection) chunk.getSection(chunk.getSectionIndex(pos.getY()));
        Bucket bucket = sections.get(key);
        if (bucket == null || bucket.field != field) {
            if (bucket != null) bucket.invalidateSection(key);
            bucket = new Bucket(field,key);
            sections.put(key,bucket);
        }
        bucket.lines.computeIfAbsent(ray.line, ignored -> new ArrayList<>()).add(ray);
        ray.buckets.add(bucket);
    }
    void unwatch(LaserRoute.Ray ray) {
        for (var bucket : ray.buckets) bucket.remove(ray);
        ray.buckets.clear();
        var iterator = ray.columns.iterator();
        while (iterator.hasNext()) {
            long key = iterator.nextLong();
            var rays = columns.get(key);
            rays.remove(ray);
            if (rays.isEmpty()) columns.remove(key);
        }
        ray.columns.clear();
    }
    public static void chunkChanged(ServerLevel level, long column) {
        var network = LEVELS.get(level);
        if (network == null) return;
        var rays = network.columns.get(column);
        if (rays != null) for (var ray : rays) ray.dirty();
    }
    @SubscribeEvent public static void chunkLoad(ChunkEvent.Load event) { availability(event); }
    @SubscribeEvent public static void chunkUnload(ChunkEvent.Unload event) { availability(event); }
    private static void availability(ChunkEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk)
            chunkChanged(level, chunk.getPos().toLong());
    }
    @SubscribeEvent public static void reload(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) for (var network : LEVELS.values())
            for (var bucket : network.sections.values()) bucket.invalidateSection(bucket.key);
    }
    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            var network = LEVELS.remove(level);
            if (network != null) for (var route : network.roots.values()) route.close();
        }
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        for (var network : LEVELS.values()) network.finishTick();
    }
    static LaserNetwork active(ServerLevel level) { return LEVELS.get(level); }
    long scans;
    void finishTick() {
        var iterator = roots.values().iterator();
        while (iterator.hasNext()) {
            var route = iterator.next();
            if (route.lastUsed != level.getGameTime() || route.port.isRemoved()) {
                route.close();
                iterator.remove();
            }
        }
        // A bounded number of 256-cell scans. New branches join the tail.
        long start = System.nanoTime();
        for (int i = 0; i < 64 && !pending.isEmpty(); i++) {
            pending.removeFirst().scan();
            if (System.nanoTime() - start >= 1_000_000L) break;
        }
    }
}
