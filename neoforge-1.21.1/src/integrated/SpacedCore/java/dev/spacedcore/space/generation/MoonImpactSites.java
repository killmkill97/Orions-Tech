package dev.spacedcore.space.generation;

import dev.spacedcore.registry.NFContent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;

/** Lunar impact craters shared by legacy chunks and the static Moon placed feature. */
public final class MoonImpactSites {
    private static final int SPACING = 6;
    private static final int SEPARATION = 4;
    private static final int SALT = 209184731;

    private MoonImpactSites() {
    }

    public static boolean carve(ChunkAccess chunk, long worldSeed, PlanetGenerationSettings profile) {
        int minimumY = chunk.getMinBuildHeight();
        int maximumY = chunk.getMaxBuildHeight() - 1;
        int chunkMinX = chunk.getPos().getMinBlockX();
        int chunkMinZ = chunk.getPos().getMinBlockZ();
        int[] terrainHeights = new int[16 * 16];
        int[] craterFloors = new int[16 * 16];
        for (int localX = 0; localX < 16; localX++) {
            for (int localZ = 0; localZ < 16; localZ++) {
                int terrainHeight = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, localX, localZ);
                if (terrainHeight <= minimumY) {
                    terrainHeight = PlanetTerrainSampler.terrainHeight(
                            profile, chunkMinX + localX, chunkMinZ + localZ);
                }
                terrainHeight = Math.min(maximumY, terrainHeight);
                int index = localX * 16 + localZ;
                terrainHeights[index] = terrainHeight;
                craterFloors[index] = terrainHeight;
            }
        }

        int chunkX = chunk.getPos().x;
        int chunkZ = chunk.getPos().z;
        for (int offsetX = -1; offsetX <= 1; offsetX++) {
            for (int offsetZ = -1; offsetZ <= 1; offsetZ++) {
                int anchorChunkX = chunkX + offsetX;
                int anchorChunkZ = chunkZ + offsetZ;
                if (!isAnchor(worldSeed, anchorChunkX, anchorChunkZ)) {
                    continue;
                }
                long siteHash = siteHash(worldSeed, anchorChunkX, anchorChunkZ);
                int centerX = anchorChunkX * 16 + 8;
                int centerZ = anchorChunkZ * 16 + 8;
                int radius = 7 + (int) Math.floorMod(siteHash >>> 8, 5L);
                int maxDepth = 4 + (int) Math.floorMod(siteHash >>> 16, 4L);
                for (int localX = 0; localX < 16; localX++) {
                    int worldX = chunkMinX + localX;
                    for (int localZ = 0; localZ < 16; localZ++) {
                        int worldZ = chunkMinZ + localZ;
                        double distance = Math.hypot(worldX - centerX, worldZ - centerZ);
                        if (distance >= radius) {
                            continue;
                        }
                        double shape = 1.0D - distance / radius;
                        int depth = Math.max(1, (int) Math.round(maxDepth * Math.pow(shape, 1.35D)));
                        int index = localX * 16 + localZ;
                        craterFloors[index] = Math.min(craterFloors[index], terrainHeights[index] - depth);
                    }
                }
            }
        }

        BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
        BlockState craterFloor = NFContent.MOON_ROCK.get().defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        Heightmap worldSurface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        boolean changed = false;
        for (int localX = 0; localX < 16; localX++) {
            for (int localZ = 0; localZ < 16; localZ++) {
                int index = localX * 16 + localZ;
                int terrainHeight = terrainHeights[index];
                int floor = Math.max(minimumY + 1, craterFloors[index]);
                if (floor >= terrainHeight) {
                    continue;
                }
                changed = true;
                for (int y = floor + 1; y <= terrainHeight; y++) {
                    chunk.setBlockState(position.set(chunkMinX + localX, y, chunkMinZ + localZ), air, false);
                }
                chunk.setBlockState(position.set(chunkMinX + localX, floor, chunkMinZ + localZ), craterFloor, false);
                worldSurface.update(localX, terrainHeight, localZ, air);
                worldSurface.update(localX, floor, localZ, craterFloor);
            }
        }
        return changed;
    }

    private static long siteHash(long seed, int chunkX, int chunkZ) {
        return mix64(seed ^ 0x6A09E667F3BCC909L
                ^ (long) chunkX * 0x9E3779B97F4A7C15L
                ^ (long) chunkZ * 0xC2B2AE3D27D4EB4FL);
    }

    private static boolean isAnchor(long seed, int chunkX, int chunkZ) {
        int regionX = Math.floorDiv(chunkX, SPACING);
        int regionZ = Math.floorDiv(chunkZ, SPACING);
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setLargeFeatureWithSalt(seed, regionX, regionZ, SALT);
        int spread = SPACING - SEPARATION;
        int anchorX = regionX * SPACING + random.nextInt(spread);
        int anchorZ = regionZ * SPACING + random.nextInt(spread);
        return chunkX == anchorX && chunkZ == anchorZ;
    }

    private static long mix64(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }
}
