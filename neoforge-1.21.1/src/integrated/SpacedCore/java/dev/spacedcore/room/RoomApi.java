package dev.spacedcore.room;

import dev.spacedcore.block.entity.RoomControllerBlockEntity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/** Lightweight active-room index queried by recipe processors without rescanning room shells. */
public final class RoomApi {
    private static final Map<ServerLevel, Map<BlockPos, ActiveRoom>> ACTIVE_ROOMS = new WeakHashMap<>();

    private RoomApi() {
    }

    public static synchronized void update(
            ServerLevel level,
            BlockPos controller,
            ResourceLocation roomType,
            RoomBounds bounds
    ) {
        ACTIVE_ROOMS.computeIfAbsent(level, ignored -> new LinkedHashMap<>())
                .put(controller.immutable(), new ActiveRoom(controller.immutable(), roomType, bounds));
    }

    public static synchronized void remove(ServerLevel level, BlockPos controller) {
        Map<BlockPos, ActiveRoom> rooms = ACTIVE_ROOMS.get(level);
        if (rooms != null) {
            rooms.remove(controller);
        }
    }

    public static boolean isSatisfied(
            ServerLevel level,
            BlockPos machinePos,
            @Nullable ResourceLocation requiredRoom
    ) {
        return requiredRoom == null || find(level, List.of(machinePos), requiredRoom, false) != null;
    }

    /** Room satisfaction variant that also accepts positions on the shell, doors, and corners. */
    public static boolean isSatisfiedIncludingShell(
            ServerLevel level,
            BlockPos position,
            @Nullable ResourceLocation requiredRoom
    ) {
        return requiredRoom == null || find(level, List.of(position), requiredRoom, true) != null;
    }

    public static boolean isSatisfied(
            ServerLevel level,
            Iterable<BlockPos> machinePositions,
            @Nullable ResourceLocation requiredRoom
    ) {
        if (requiredRoom == null) {
            return true;
        }
        List<BlockPos> positions = new ArrayList<>();
        machinePositions.forEach(positions::add);
        return find(level, positions, requiredRoom, false) != null;
    }

    @Nullable
    private static synchronized ActiveRoom find(
            ServerLevel level,
            List<BlockPos> positions,
            ResourceLocation requiredRoom,
            boolean includeShell
    ) {
        Map<BlockPos, ActiveRoom> rooms = ACTIVE_ROOMS.get(level);
        if (rooms == null || positions.isEmpty()) {
            return null;
        }
        List<BlockPos> stale = new ArrayList<>();
        for (ActiveRoom room : rooms.values()) {
            if (!room.roomType().equals(requiredRoom)) {
                continue;
            }
            if (!level.hasChunkAt(room.controller())) {
                continue;
            }
            if (!(level.getBlockEntity(room.controller()) instanceof RoomControllerBlockEntity controller)) {
                stale.add(room.controller());
                continue;
            }
            if (!controller.isOperational()) {
                continue;
            }
            boolean allInside = true;
            for (BlockPos position : positions) {
                if (!(includeShell
                        ? room.bounds().containsShell(position)
                        : room.bounds().containsInterior(position))) {
                    allInside = false;
                    break;
                }
            }
            if (allInside) {
                stale.forEach(rooms::remove);
                return room;
            }
        }
        stale.forEach(rooms::remove);
        return null;
    }

    private record ActiveRoom(BlockPos controller, ResourceLocation roomType, RoomBounds bounds) {
    }
}
