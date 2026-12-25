package dev.spacedcore.rocket;

import dev.spacedcore.space.OrbitDimensions;
import dev.spacedcore.space.SpaceDisplayName;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import org.jetbrains.annotations.Nullable;

/** The overworld owns the index so a telescope never needs to load a remote station to list it. */
public final class OrbitalStations extends SavedData {
    private static final Factory<OrbitalStations> FACTORY = new Factory<>(OrbitalStations::new, OrbitalStations::load);
    private static final int SPACING = 2048;
    private static final int UPDATE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final List<BlockPos> FLOOR = BlockPos.betweenClosedStream(-2, 0, -2, 2, 0, 2)
            .map(BlockPos::immutable).sorted(Comparator.comparingDouble(pos -> pos.distSqr(BlockPos.ZERO))).toList();

    public record Station(UUID id, GlobalPos location, @Nullable UUID owner, String name, boolean dock, boolean built) {}
    private final Map<UUID, Station> entries = new LinkedHashMap<>();
    private final Map<GlobalPos, UUID> docks = new java.util.HashMap<>();
    private long revision;

    public static OrbitalStations get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "orionstech_orbital_stations");
    }

    public long revision() { return revision; }

    public List<Station> stations(ResourceKey<Level> dimension) {
        return entries.values().stream().filter(s -> s.built && s.location.dimension().equals(dimension)).toList();
    }

    @Nullable
    public Station station(UUID id) { return entries.get(id); }

    private void changed() {
        revision++;
        setDirty();
    }

    static void registerDock(ServerLevel level, BlockPos pos, String name) {
        if (!OrbitDimensions.isOrbit(level.dimension())) return;
        var data = get(level.getServer());
        GlobalPos position = GlobalPos.of(level.dimension(), pos.immutable());
        UUID id = data.docks.computeIfAbsent(position, ignored -> UUID.randomUUID());
        Station dock = new Station(id, position, null, name, true, true);
        if (!dock.equals(data.entries.put(id, dock))) data.changed();
    }

    static void removeDock(ServerLevel level, BlockPos pos) {
        if (!OrbitDimensions.isOrbit(level.dimension())) return;
        var data = get(level.getServer());
        UUID id = data.docks.remove(GlobalPos.of(level.dimension(), pos));
        if (id != null) {
            data.entries.remove(id);
            data.changed();
        }
    }

    /** Reserve on the server thread before departure. Retrying the same flight never allocates another plot. */
    @Nullable
    public static BlockPos reserve(ServerLevel orbit, UUID flight, @Nullable UUID owner, String ownerName) {
        if (!OrbitDimensions.isOrbit(orbit.dimension())) return null;
        var data = get(orbit.getServer());
        Station existing = data.entries.get(flight);
        if (existing != null) return !existing.dock && existing.location.dimension().equals(orbit.dimension())
                ? existing.location.pos() : null;
        // Skip occupied grid cells in constant time, then check actual distance to off-grid docks.
        var taken = new java.util.HashSet<BlockPos>();
        for (var station : data.entries.values()) {
            if (station.location.dimension().equals(orbit.dimension())) taken.add(station.location.pos());
        }
        // Square spiral. Keep each entire deck in one chunk, away from its edges.
        int x = 0, z = 0, dx = 1, dz = 0;
        for (int i = 0, probes = 0; i < 65536 && probes < 32; i++) {
            BlockPos center = new BlockPos(8 + SPACING * x, 96, 8 + SPACING * z);
            if (x == z && x != 0 || x < 0 && x == -z || x > 0 && x == 1 - z) {
                int nextX = -dz;
                dz = dx;
                dx = nextX;
            }
            x += dx;
            z += dz;
            if (taken.contains(center) || !inside(orbit, center) || !data.separated(orbit.dimension(), center)) continue;
            probes++;
            var chunk = orbit.getChunk(center.getX() >> 4, center.getZ() >> 4, ChunkStatus.EMPTY, true);
            if (chunk == null || FLOOR.stream().anyMatch(offset -> !chunk.getBlockState(center.offset(offset)).isAir())) continue;
            data.entries.put(flight, new Station(flight, GlobalPos.of(orbit.dimension(), center), owner,
                    SpaceDisplayName.sanitize(ownerName), false, false));
            data.changed();
            return center;
        }
        return null;
    }

    private static boolean inside(ServerLevel level, BlockPos center) {
        return level.isInWorldBounds(center) && level.getWorldBorder().isWithinBounds(center.offset(-2, 0, -2))
                && level.getWorldBorder().isWithinBounds(center.offset(2, 0, 2));
    }

    private boolean separated(ResourceKey<Level> dimension, BlockPos center) {
        for (var station : entries.values()) {
            if (!station.location.dimension().equals(dimension)) continue;
            BlockPos other = station.location.pos();
            long dx = center.getX() - other.getX(), dz = center.getZ() - other.getZ();
            if (dx * dx + dz * dz < (long) SPACING * SPACING) return false;
        }
        return true;
    }

    public static void cancel(MinecraftServer server, UUID flight) {
        var data = get(server);
        Station entry = data.entries.get(flight);
        if (entry != null && !entry.built) {
            data.entries.remove(flight);
            data.changed();
        }
    }

    @Nullable
    private static BlockState material(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem item) || item.getBlock() instanceof FallingBlock
                || stack.has(DataComponents.BLOCK_ENTITY_DATA) || stack.has(DataComponents.CONTAINER)
                || stack.has(DataComponents.CUSTOM_DATA)) return null;
        BlockState state = item.getBlock().defaultBlockState();
        if (state.hasBlockEntity() || state.getRenderShape() != RenderShape.MODEL || !state.getFluidState().isEmpty()
                || state.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) < 0
                || !state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) return null;
        return state;
    }

    public static boolean hasMaterial(RocketEntity rocket) {
        for (int slot = 0; slot < rocket.cargoSlotCount(); slot++) {
            if (material(rocket.cargoItem(slot)) != null) return true;
        }
        return false;
    }

    public static boolean occupied(ServerLevel level, BlockPos center) {
        return occupied(level, center, null);
    }

    static boolean occupied(ServerLevel level, BlockPos center, @Nullable RocketEntity except) {
        return !level.getEntitiesOfClass(RocketEntity.class,
                new AABB(center.offset(-2, 1, -2)).expandTowards(4, 15, 4), other -> other != except && other.isAlive()).isEmpty();
    }

    /** Commit at arrival. Placement cancellation rolls back the floor before a single cargo stack is changed. */
    public static boolean build(ServerLevel orbit, UUID flight, BlockPos anchor, RocketEntity rocket) {
        var data = get(orbit.getServer());
        var station = data.entries.get(flight);
        if (station == null || station.dock || !station.location.equals(GlobalPos.of(orbit.dimension(), anchor))) return false;
        if (station.built) return validPlatform(orbit, anchor);
        if (!inside(orbit, anchor) || occupied(orbit, anchor, rocket)) return false;
        var floor = new ArrayList<BlockState>(FLOOR.size());
        var used = new LinkedHashMap<Integer, ItemStack>();
        for (int i = 0; i < rocket.cargoSlotCount() && floor.size() < FLOOR.size(); i++) {
            var stack = rocket.cargoItem(i);
            var state = material(stack);
            if (state == null) continue;
            int count = Math.min(stack.getCount(), FLOOR.size() - floor.size());
            used.put(i, stack.copyWithCount(count));
            for (int n = 0; n < count; n++) floor.add(state);
        }
        if (floor.isEmpty()) return false;
        var owner = station.owner == null ? null : orbit.getServer().getPlayerList().getPlayer(station.owner);
        var snapshots = new ArrayList<BlockSnapshot>(floor.size());
        for (int i = 0; i < floor.size(); i++) {
            var pos = anchor.offset(FLOOR.get(i));
            if (!orbit.getBlockState(pos).isAir() || !floor.get(i).canSurvive(orbit, pos)
                    || owner != null && !orbit.mayInteract(owner, pos)) return false;
            snapshots.add(BlockSnapshot.create(orbit.dimension(), orbit, pos));
        }
        int placed = 0;
        boolean committed = false;
        try {
            for (int i = 0; i < floor.size(); i++) {
                BlockPos pos = anchor.offset(FLOOR.get(i));
                if (!orbit.getBlockState(pos).isAir() || !orbit.setBlock(pos, floor.get(i), UPDATE_FLAGS)) return false;
                placed++;
            }
            var actor = owner != null && owner.level() == orbit ? owner : rocket;
            if (snapshots.size() == 1 ? EventHooks.onBlockPlace(actor, snapshots.getFirst(), Direction.UP)
                    : EventHooks.onMultiBlockPlace(actor, snapshots, Direction.UP)) return false;
            for (int i = 0; i < floor.size(); i++) {
                if (orbit.getBlockState(anchor.offset(FLOOR.get(i))) != floor.get(i)) return false;
            }
            for (var debit : used.entrySet()) {
                ItemStack current = rocket.cargoItem(debit.getKey());
                if (!ItemStack.isSameItemSameComponents(current, debit.getValue())
                        || current.getCount() < debit.getValue().getCount()) return false;
            }
            used.forEach((slot, amount) -> {
                ItemStack current = rocket.cargoItem(slot);
                rocket.setCargoItem(slot, current.copyWithCount(current.getCount() - amount.getCount()));
            });
            data.entries.put(flight, new Station(flight, station.location, station.owner, station.name, false, true));
            data.changed();
            committed = true;
        } finally {
            if (!committed) {
                for (int i = placed - 1; i >= 0; i--) snapshots.get(i).restore(UPDATE_FLAGS);
            }
        }
        for (int i = 0; i < floor.size(); i++) {
            orbit.updateNeighborsAt(anchor.offset(FLOOR.get(i)), floor.get(i).getBlock());
        }
        return true;
    }

    public static boolean validPlatform(ServerLevel orbit, BlockPos anchor) {
        if (!inside(orbit, anchor)) return false;
        GlobalPos location = GlobalPos.of(orbit.dimension(), anchor);
        var data = get(orbit.getServer());
        if (data.entries.values().stream().noneMatch(s -> !s.dock && s.built && s.location.equals(location))) return false;
        var chunk = orbit.getChunk(anchor.getX() >> 4, anchor.getZ() >> 4, ChunkStatus.EMPTY, true);
        return chunk != null && chunk.getBlockState(anchor).isCollisionShapeFullBlock(chunk, anchor);
    }

    public static boolean validDestination(ServerLevel orbit, BlockPos anchor) {
        if (validPlatform(orbit, anchor)) return true;
        for (Station station : get(orbit.getServer()).stations(orbit.dimension())) {
            BlockPos assembler = station.location.pos();
            if (!station.dock || assembler.getY() != anchor.getY() || !assembler.closerThan(anchor, 4097)) continue;
            var pad = RocketStructure.findStationPad(orbit, assembler).pad();
            if (pad != null && anchor.equals(pad.center())) return true;
        }
        return false;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        ListTag list = new ListTag();
        for (Station station : entries.values()) {
            CompoundTag row = new CompoundTag();
            row.putUUID("Id", station.id);
            OrbitalFlight.put(row, "Location", station.location);
            if (station.owner != null) row.putUUID("Owner", station.owner);
            row.putString("Name", station.name);
            row.putBoolean("Dock", station.dock);
            row.putBoolean("Built", station.built);
            list.add(row);
        }
        tag.put("Stations", list);
        return tag;
    }

    private static OrbitalStations load(CompoundTag tag, HolderLookup.Provider lookup) {
        var data = new OrbitalStations();
        for (Tag value : tag.getList("Stations", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) value;
            var position = OrbitalFlight.get(row, "Location");
            if (position == null || !row.hasUUID("Id") || !OrbitDimensions.isOrbit(position.dimension())) continue;
            var station = new Station(row.getUUID("Id"), position, row.hasUUID("Owner") ? row.getUUID("Owner") : null,
                    SpaceDisplayName.sanitize(row.getString("Name")), row.getBoolean("Dock"), row.getBoolean("Built"));
            data.entries.put(station.id, station);
            if (station.dock) data.docks.put(position, station.id);
        }
        return data;
    }
}
