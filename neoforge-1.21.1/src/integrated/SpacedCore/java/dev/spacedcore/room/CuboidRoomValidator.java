package dev.spacedcore.room;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Generic odd-footprint cuboid room detector with a ceiling-centred controller. */
public final class CuboidRoomValidator {
    private CuboidRoomValidator() {
    }

    public static RoomValidationResult validate(
            ServerLevel level,
            BlockPos controllerPos,
            int minimumSize,
            int maximumSize,
            boolean requireDoor,
            ShellRules rules
    ) {
        int maxRadius = (maximumSize - 1) / 2;
        int west = scanCeiling(level, controllerPos, -1, 0, maxRadius, rules);
        int east = scanCeiling(level, controllerPos, 1, 0, maxRadius, rules);
        int north = scanCeiling(level, controllerPos, 0, -1, maxRadius, rules);
        int south = scanCeiling(level, controllerPos, 0, 1, maxRadius, rules);
        int minimumRadius = (minimumSize - 1) / 2;
        if (west < minimumRadius || east < minimumRadius || north < minimumRadius || south < minimumRadius) {
            return invalid("room.spaced_core.error.too_small");
        }
        if (west != east || north != south) {
            return invalid("room.spaced_core.error.not_centered");
        }

        int minX = controllerPos.getX() - west;
        int maxX = controllerPos.getX() + east;
        int minZ = controllerPos.getZ() - north;
        int maxZ = controllerPos.getZ() + south;
        int h1 = scanCornerHeight(level, new BlockPos(minX, controllerPos.getY(), minZ), maximumSize, rules);
        int h2 = scanCornerHeight(level, new BlockPos(maxX, controllerPos.getY(), minZ), maximumSize, rules);
        int h3 = scanCornerHeight(level, new BlockPos(minX, controllerPos.getY(), maxZ), maximumSize, rules);
        int h4 = scanCornerHeight(level, new BlockPos(maxX, controllerPos.getY(), maxZ), maximumSize, rules);
        if (h1 < minimumSize || h1 != h2 || h1 != h3 || h1 != h4) {
            return invalid("room.spaced_core.error.invalid_height");
        }

        RoomBounds bounds = new RoomBounds(
                new BlockPos(minX, controllerPos.getY() - h1 + 1, minZ),
                new BlockPos(maxX, controllerPos.getY(), maxZ)
        );
        int doorBlocks = 0;
        for (int y = bounds.min().getY(); y <= bounds.max().getY(); y++) {
            for (int x = bounds.min().getX(); x <= bounds.max().getX(); x++) {
                for (int z = bounds.min().getZ(); z <= bounds.max().getZ(); z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!level.hasChunkAt(pos)) {
                        return invalid("room.spaced_core.error.unloaded");
                    }
                    BlockState state = level.getBlockState(pos);
                    ShellRole role = roleAt(bounds, controllerPos, pos);
                    if (role == null) {
                        if (state.is(RoomTags.ROOM_FORBIDDEN)) {
                            return RoomValidationResult.invalid(Component.translatable(
                                    "room.spaced_core.error.forbidden_block",
                                    pos.getX(),
                                    pos.getY(),
                                    pos.getZ()
                            ));
                        }
                        continue;
                    }
                    if (!rules.matches(level, pos, state, role)) {
                        return RoomValidationResult.invalid(Component.translatable(
                                "room.spaced_core.error.invalid_block",
                                pos.getX(),
                                pos.getY(),
                                pos.getZ()
                        ));
                    }
                    if (role == ShellRole.WALL && rules.isDoor(state)) {
                        doorBlocks++;
                    }
                }
            }
        }
        if (requireDoor && doorBlocks < 2) {
            return invalid("room.spaced_core.error.missing_door");
        }
        return RoomValidationResult.formed(bounds);
    }

    private static int scanCeiling(
            ServerLevel level,
            BlockPos controller,
            int stepX,
            int stepZ,
            int maxRadius,
            ShellRules rules
    ) {
        for (int distance = 1; distance <= maxRadius + 1; distance++) {
            BlockPos pos = controller.offset(stepX * distance, 0, stepZ * distance);
            if (!level.hasChunkAt(pos) || !rules.isCeilingScanBlock(level.getBlockState(pos))) {
                return distance - 1;
            }
        }
        return -1;
    }

    private static int scanCornerHeight(
            ServerLevel level,
            BlockPos topCorner,
            int maximumSize,
            ShellRules rules
    ) {
        for (int distance = 0; distance <= maximumSize; distance++) {
            BlockPos pos = topCorner.below(distance);
            if (!level.hasChunkAt(pos)
                    || !rules.matches(level, pos, level.getBlockState(pos), ShellRole.EDGE)) {
                return distance;
            }
        }
        return -1;
    }

    private static ShellRole roleAt(RoomBounds bounds, BlockPos controller, BlockPos pos) {
        if (pos.equals(controller)) {
            return ShellRole.CONTROLLER;
        }
        boolean xEdge = pos.getX() == bounds.min().getX() || pos.getX() == bounds.max().getX();
        boolean yFloor = pos.getY() == bounds.min().getY();
        boolean yCeiling = pos.getY() == bounds.max().getY();
        boolean zEdge = pos.getZ() == bounds.min().getZ() || pos.getZ() == bounds.max().getZ();
        if (!xEdge && !yFloor && !yCeiling && !zEdge) {
            return null;
        }
        if ((xEdge && zEdge) || ((yFloor || yCeiling) && (xEdge || zEdge))) {
            return ShellRole.EDGE;
        }
        if (yFloor) {
            return ShellRole.FLOOR;
        }
        if (yCeiling) {
            return ShellRole.CEILING;
        }
        return ShellRole.WALL;
    }

    private static RoomValidationResult invalid(String translationKey) {
        return RoomValidationResult.invalid(Component.translatable(translationKey));
    }

    public enum ShellRole {
        CONTROLLER,
        EDGE,
        FLOOR,
        CEILING,
        WALL
    }

    public interface ShellRules {
        boolean isCeilingScanBlock(BlockState state);

        boolean matches(ServerLevel level, BlockPos pos, BlockState state, ShellRole role);

        boolean isDoor(BlockState state);
    }
}
