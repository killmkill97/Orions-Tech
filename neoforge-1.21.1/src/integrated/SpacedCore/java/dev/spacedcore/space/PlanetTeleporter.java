package dev.spacedcore.space;

import dev.spacedcore.registry.NFContent;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/** Creates a planet's own dimension on demand, then moves the player into it. */
public final class PlanetTeleporter {
    private PlanetTeleporter() {
    }

    public static boolean teleport(ServerPlayer player, PlanetData planet) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return false;
        }
        ServerLevel target = DynamicPlanetDimensionManager.ensureLevel(server, planet);
        if (target == null) {
            return false;
        }
        int x = 0;
        int z = 0;
        // A freshly constructed ServerLevel has no loaded chunks yet. Level#getHeight
        // returns minBuildHeight without loading one, which placed the arrival platform
        // at the bottom of the world. Load the destination chunk before sampling it.
        target.getChunk(x >> 4, z >> 4);
        int firstFreeY = target.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        int y = Math.max(target.getMinBuildHeight() + 1, firstFreeY - 1);
        createArrivalPlatform(target, x, y, z);
        player.teleportTo(
                target,
                x + 0.5D,
                y + 1.0D,
                z + 0.5D,
                Set.of(),
                player.getYRot(),
                player.getXRot()
        );
        return true;
    }

    /** Returns a player from a generated planet to the Overworld shared spawn. */
    public static boolean teleportToOverworld(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return false;
        }
        ServerLevel target = server.overworld();
        BlockPos spawn = target.getSharedSpawnPos();
        int x = spawn.getX();
        int z = spawn.getZ();
        target.getChunk(x >> 4, z >> 4);
        int y = Math.max(
                target.getMinBuildHeight() + 1,
                target.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z)
        );
        player.teleportTo(
                target,
                x + 0.5D,
                y,
                z + 0.5D,
                Set.of(),
                player.getYRot(),
                player.getXRot()
        );
        return true;
    }

    private static void createArrivalPlatform(ServerLevel level, int centerX, int y, int centerZ) {
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                level.setBlockAndUpdate(
                        new BlockPos(centerX + x, y, centerZ + z),
                        NFContent.PLANETARY_REGOLITH.get().defaultBlockState()
                );
                for (int clearY = 1; clearY <= 3; clearY++) {
                    level.setBlockAndUpdate(new BlockPos(centerX + x, y + clearY, centerZ + z), Blocks.AIR.defaultBlockState());
                }
            }
        }
    }
}
