package dev.kmutliblock.item;

import dev.kmutliblock.Kmutliblock;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Per-player client/server selection state shared by the pattern tools. */
@EventBusSubscriber(modid = Kmutliblock.MOD_ID)
public final class MultiblockSelection {
    static final long MAX_AREA_VOLUME = 8_388_608L;
    static final int MAX_CONNECTED_BLOCKS = 8_192;
    private static final int SLICES_PER_TICK = 4;
    private static final LinkedHashMap<UUID, ConnectedScan> SCANS = new LinkedHashMap<>();

    private static final Map<UUID, Selection> SERVER = new HashMap<>();
    private static final Map<UUID, Selection> CLIENT = new HashMap<>();
    private static final Map<UUID, PendingPoint> SERVER_POINTS = new HashMap<>();

    private MultiblockSelection() {
    }

    static boolean toggle(ServerPlayer player, BlockPos pos) {
        Selection selection = selection(player, player.level(), false);
        boolean added = !selection.positions.remove(pos);
        if (added) selection.positions.add(pos.immutable());
        SelectionSync.send(player, added ? SelectionSync.Action.ADD : SelectionSync.Action.REMOVE, pos.asLong());
        return added;
    }

    static int count(Player player, Level level) {
        return selection(player, level, level.isClientSide()).positions.size();
    }

    static Set<BlockPos> positions(Player player, ResourceKey<Level> dimension) {
        Selection selection = CLIENT.get(player.getUUID());
        return selection == null || !selection.dimension.equals(dimension)
                ? Set.of() : selection.view;
    }

    static Set<BlockPos> serverPositions(Player player, Level level) {
        return Set.copyOf(selection(player, level, false).positions);
    }

    static void clear(Player player, Level level) {
        if (level.isClientSide()) {
            CLIENT.remove(player.getUUID());
        } else if (player instanceof ServerPlayer serverPlayer) {
            forget(player.getUUID());
            SelectionSync.send(serverPlayer, SelectionSync.Action.CLEAR);
        }
    }

    public static void clearClient() {
        CLIENT.clear();
    }

    static void apply(Player player, SelectionSync packet) {
        Level level = player.level();
        if (!level.isClientSide() || !level.dimension().location().equals(packet.dimension())) return;
        long[] positions = packet.positions();
        switch (packet.action()) {
            case CLEAR -> CLIENT.remove(player.getUUID());
            case AREA -> {
                if (positions.length != 2) return;
                BlockPos first = BlockPos.of(positions[0]), second = BlockPos.of(positions[1]);
                if (volume(first, second) <= MAX_AREA_VOLUME) addArea(player, level, first, second);
            }
            case ADD, REMOVE -> {
                Selection selection = selection(player, level, true);
                for (long packed : positions) {
                    BlockPos pos = BlockPos.of(packed);
                    if (packet.action() == SelectionSync.Action.ADD) selection.positions.add(pos);
                    else selection.positions.remove(pos);
                }
            }
        }
    }

    static AreaResult selectArea(ServerPlayer player, Level level, BlockPos corner) {
        PendingPoint first = SERVER_POINTS.get(player.getUUID());
        if (first == null || !first.dimension.equals(level.dimension())) {
            SERVER_POINTS.put(player.getUUID(), new PendingPoint(level.dimension(), corner.immutable()));
            return new AreaResult(true, 0, 0, first == null ? corner : first.position, corner);
        }

        long volume = volume(first.position, corner);
        if (volume > MAX_AREA_VOLUME) {
            return new AreaResult(false, 0, volume, first.position, corner);
        }
        int added = addArea(player, level, first.position, corner);
        SERVER_POINTS.remove(player.getUUID());
        SelectionSync.send(player, SelectionSync.Action.AREA, first.position.asLong(), corner.asLong());
        return new AreaResult(false, added, volume, first.position, corner);
    }

    private static int addArea(Player player, Level level, BlockPos first, BlockPos corner) {
        int added = 0;
        Selection selection = selection(player, level, level.isClientSide());
        int minX = Math.min(first.getX(), corner.getX());
        int minY = Math.min(first.getY(), corner.getY());
        int minZ = Math.min(first.getZ(), corner.getZ());
        int maxX = Math.max(first.getX(), corner.getX());
        int maxY = Math.max(first.getY(), corner.getY());
        int maxZ = Math.max(first.getZ(), corner.getZ());
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!level.getBlockState(pos).isAir() && selection.positions.add(pos)) {
                        added++;
                    }
                }
            }
        }
        return added;
    }

    static boolean busy(ServerPlayer player) {
        if (!SCANS.containsKey(player.getUUID())) return false;
        player.displayClientMessage(Component.translatable("message.kmutliblock.connected.busy"), true);
        return true;
    }

    static void selectConnected(ServerPlayer player, BlockPos start) {
        if (busy(player)) return;
        Block target = ConnectedScan.loadedBlock(player.serverLevel(), start);
        if (target != null) {
            SCANS.put(player.getUUID(), new ConnectedScan(player.serverLevel(), start, target));
        }
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        // Take at most one slice per player. Unfinished searches go to the back of the queue.
        int slices = Math.min(SLICES_PER_TICK, SCANS.size());
        for (int i = 0; i < slices; i++) {
            var entry = SCANS.pollFirstEntry();
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(entry.getKey());
            ConnectedScan scan = entry.getValue();
            if (player == null || !player.level().dimension().equals(scan.dimension)) continue;
            Selection selection = selection(player, player.level(), false);
            long[] delta = scan.advance(player.serverLevel(), selection.positions);
            if (delta.length > 0) SelectionSync.send(player, SelectionSync.Action.ADD, delta);
            if (!scan.finished()) {
                SCANS.put(entry.getKey(), scan);
                continue;
            }
            player.sendSystemMessage(Component.translatable("message.kmutliblock.connected.done",
                    scan.matched, BuiltInRegistries.BLOCK.getKey(scan.target).toString(), scan.added, selection.positions.size()));
            if (scan.truncated()) {
                player.sendSystemMessage(Component.translatable("message.kmutliblock.connected.limit",
                        MAX_CONNECTED_BLOCKS).withStyle(ChatFormatting.YELLOW));
            }
        }
    }

    private static void forget(UUID id) {
        SCANS.remove(id);
        SERVER.remove(id);
        SERVER_POINTS.remove(id);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) forget(player.getUUID());
    }

    @SubscribeEvent
    public static void dimensionChanged(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player, player.level());
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        SCANS.clear();
        SERVER.clear();
        SERVER_POINTS.clear();
    }

    private static Selection selection(Player player, Level level, boolean client) {
        Map<UUID, Selection> selections = map(client);
        Selection current = selections.get(player.getUUID());
        if (current == null || !current.dimension.equals(level.dimension())) {
            current = new Selection(level.dimension());
            selections.put(player.getUUID(), current);
        }
        return current;
    }

    private static Map<UUID, Selection> map(boolean client) {
        return client ? CLIENT : SERVER;
    }

    private static long volume(BlockPos first, BlockPos second) {
        long x = Math.abs((long) first.getX() - second.getX()) + 1L;
        long y = Math.abs((long) first.getY() - second.getY()) + 1L;
        long z = Math.abs((long) first.getZ() - second.getZ()) + 1L;
        return x * y * z;
    }

    static String formatPos(BlockPos pos) {
        return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }

    record AreaResult(boolean awaitingSecondCorner, int added, long volume, BlockPos first, BlockPos second) {
    }

    private static final class Selection {
        private final ResourceKey<Level> dimension;
        private final LinkedHashSet<BlockPos> positions = new LinkedHashSet<>();
        private final Set<BlockPos> view = Collections.unmodifiableSet(positions);

        private Selection(ResourceKey<Level> dimension) {
            this.dimension = dimension;
        }
    }

    private record PendingPoint(ResourceKey<Level> dimension, BlockPos position) {
    }
}

