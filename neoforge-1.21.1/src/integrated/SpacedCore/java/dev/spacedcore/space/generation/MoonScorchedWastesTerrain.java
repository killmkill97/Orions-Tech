package dev.spacedcore.space.generation;

import dev.spacedcore.registry.NFContent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;

/** Adds lava and magma to existing far-side crater footprints in Scorched Wastes. */
final class MoonScorchedWastesTerrain {
    private static final double CRATER_CELL_SIZE = 1_024.0D;
    private static final long CRATER_SALT = 0x3B6F_18D2_A4C9_57E0L;
    private static final int CRATER_LOOKUP_MARGIN = 140;
    private static final double VOLCANO_MIN_RADIUS = 172.0D;
    private static final double VOLCANO_RADIUS_RANGE = 48.0D;
    private static final double VOLCANO_MIN_HEIGHT = 190.0D;
    private static final double VOLCANO_HEIGHT_RANGE = 44.0D;
    private static final double CALDERA_RADIUS = 0.30D;
    private static final double CALDERA_LAVA_RADIUS = 0.24D;
    private static final long VOLCANO_SALT = 0x5E71_9C24_B3A6_D80FL;

    private MoonScorchedWastesTerrain() {
    }

    static void fillScorchedCraterLava(WorldGenLevel level, ChunkAccess chunk) {
        ChunkPos chunkPos = chunk.getPos();
        int minX = chunkPos.getMinBlockX();
        int minZ = chunkPos.getMinBlockZ();
        int maxX = minX + 15;
        int maxZ = minZ + 15;
        int minimumY = chunk.getMinBuildHeight();
        int maximumY = chunk.getMaxBuildHeight() - 1;
        int[] surfaceYs = new int[16 * 16];
        for (int localX = 0; localX < 16; localX++) {
            for (int localZ = 0; localZ < 16; localZ++) {
                surfaceYs[localX * 16 + localZ] = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, localX, localZ) - 1;
            }
        }

        int firstCellX = fastFloor((minX - CRATER_LOOKUP_MARGIN) / CRATER_CELL_SIZE);
        int lastCellX = fastFloor((maxX + CRATER_LOOKUP_MARGIN) / CRATER_CELL_SIZE);
        int firstCellZ = fastFloor((minZ - CRATER_LOOKUP_MARGIN) / CRATER_CELL_SIZE);
        int lastCellZ = fastFloor((maxZ + CRATER_LOOKUP_MARGIN) / CRATER_CELL_SIZE);
        BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();

        for (int cellX = firstCellX; cellX <= lastCellX; cellX++) {
            for (int cellZ = firstCellZ; cellZ <= lastCellZ; cellZ++) {
                long hash = hash(MoonBiomeSource.DEFAULT_BIOME_NOISE_SEED ^ CRATER_SALT, cellX, cellZ);
                double centerX = (cellX + unit(hash)) * CRATER_CELL_SIZE;
                double centerZ = (cellZ + unit(mix64(hash))) * CRATER_CELL_SIZE;
                boolean giant = unit(mix64(hash + 1L)) < 0.18D;
                double radius = giant
                        ? 64.0D + unit(mix64(hash + 2L)) * 32.0D
                        : 32.0D + unit(mix64(hash + 3L)) * 8.0D;
                if (centerX + radius * 1.16D < minX || centerX - radius * 1.16D > maxX
                        || centerZ + radius * 1.16D < minZ || centerZ - radius * 1.16D > maxZ) {
                    continue;
                }

                for (int localX = 0; localX < 16; localX++) {
                    int worldX = minX + localX;
                    for (int localZ = 0; localZ < 16; localZ++) {
                        int worldZ = minZ + localZ;
                        if (!MoonBiomeSource.isScorchedWastes(
                                MoonBiomeSource.DEFAULT_BIOME_NOISE_SEED, worldX, worldZ)) {
                            continue;
                        }
                        double normalizedDistance = Math.hypot(worldX - centerX, worldZ - centerZ) / radius;
                        BlockState replacement = craterLavaState(hash, worldX, worldZ, normalizedDistance, giant);
                        if (replacement == null) {
                            continue;
                        }

                        int y = surfaceYs[localX * 16 + localZ];
                        if (y <= minimumY || y >= maximumY) {
                            continue;
                        }
                        position.set(worldX, y, worldZ);
                        BlockState existing = level.getBlockState(position);
                        if (!isNaturalLunarSurface(existing)) {
                            continue;
                        }
                        if (level.setBlock(position, replacement, 2) && replacement.is(Blocks.LAVA)) {
                            level.scheduleTick(position, Fluids.LAVA, 1);
                        }
                    }
                }
            }
        }
    }

    /**
     * Builds rare, world-seed-dependent caldera volcanoes in Scorched Wastes.
     * Each cone is added above the natural surface so its placement and profile
     * are derived from the same world seed.
     */
    static void buildScorchedVolcanoes(WorldGenLevel level, ChunkAccess chunk) {
        long worldSeed = level.getSeed();
        ChunkPos chunkPos = chunk.getPos();
        int minX = chunkPos.getMinBlockX();
        int minZ = chunkPos.getMinBlockZ();
        int minimumY = chunk.getMinBuildHeight();
        int maximumY = chunk.getMaxBuildHeight() - 1;
        int[] surfaceYs = new int[16 * 16];
        for (int localX = 0; localX < 16; localX++) {
            for (int localZ = 0; localZ < 16; localZ++) {
                surfaceYs[localX * 16 + localZ] = chunk.getHeight(
                        Heightmap.Types.WORLD_SURFACE_WG, localX, localZ) - 1;
            }
        }

        BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
        BlockState moonRock = NFContent.MOON_ROCK.get().defaultBlockState();
        BlockState basalt = Blocks.BASALT.defaultBlockState();
        BlockState lava = Blocks.LAVA.defaultBlockState();
        BlockState calderaLava = lava;
        for (int localX = 0; localX < 16; localX++) {
            int worldX = minX + localX;
            for (int localZ = 0; localZ < 16; localZ++) {
                int worldZ = minZ + localZ;
                if (!MoonBiomeSource.isScorchedWastes(
                        MoonBiomeSource.DEFAULT_BIOME_NOISE_SEED, worldX, worldZ)) {
                    continue;
                }

                Volcano volcano = volcanoAt(worldSeed, worldX, worldZ);
                if (volcano == null) {
                    continue;
                }
                double rise = volcano.heightAt(worldX, worldZ);
                if (rise <= 0.0D) {
                    continue;
                }

                int surfaceY = surfaceYs[localX * 16 + localZ];
                int topY = Math.min(maximumY, surfaceY + (int) Math.round(rise));
                if (surfaceY <= minimumY || topY <= surfaceY || surfaceY >= maximumY) {
                    continue;
                }

                // Do not build through structures or unrelated features. Only
                // natural lunar surface columns with open space above are valid.
                position.set(worldX, surfaceY, worldZ);
                if (!isVolcanoReplaceable(level.getBlockState(position))) {
                    continue;
                }
                boolean safeColumn = true;
                for (int y = surfaceY + 1; y <= topY; y++) {
                    position.set(worldX, y, worldZ);
                    if (!level.getBlockState(position).isAir()) {
                        safeColumn = false;
                        break;
                    }
                }
                if (!safeColumn) {
                    continue;
                }

                int lavaLevel = Math.min(maximumY, surfaceY + (int) Math.round(volcano.height() * 0.62D));
                int coreBottom = surfaceY + (int) Math.round(volcano.height() * 0.20D);
                boolean lavaCore = volcano.distance(worldX, worldZ) <= 9.0D;
                for (int y = surfaceY + 1; y <= topY; y++) {
                    position.set(worldX, y, worldZ);
                    BlockState desired = lavaCore && y >= coreBottom && y <= lavaLevel ? lava : moonRock;
                    if (!level.getBlockState(position).equals(desired)) {
                        level.setBlock(position, desired, 2);
                    }
                }

                double surfaceNoise = PlanetNoise.value2D(
                        volcano.hash() ^ VOLCANO_SALT, worldX / 26.0D, worldZ / 26.0D);
                position.set(worldX, topY, worldZ);
                if (topY > minimumY && !volcano.isLavaPool(worldX, worldZ)) {
                    BlockState surface = surfaceNoise > -0.06D ? basalt : moonRock;
                    if (!level.getBlockState(position).equals(surface)) {
                        level.setBlock(position, surface, 2);
                    }
                }

                if (volcano.isLavaPool(worldX, worldZ) && lavaLevel > topY) {
                    for (int y = topY + 1; y <= lavaLevel; y++) {
                        position.set(worldX, y, worldZ);
                        if (!level.getBlockState(position).equals(calderaLava)) {
                            level.setBlock(position, calderaLava, 2);
                        }
                    }
                    position.set(worldX, lavaLevel, worldZ);
                    level.scheduleTick(position, Fluids.LAVA, 1);
                } else if (volcano.isLavaOutlet(worldX, worldZ)) {
                    position.set(worldX, topY, worldZ);
                    if (level.setBlock(position, lava, 2)) {
                        level.scheduleTick(position, Fluids.LAVA, 1);
                    }
                }

                if (lavaCore && topY >= coreBottom && topY <= lavaLevel) {
                    position.set(worldX, topY, worldZ);
                    level.scheduleTick(position, Fluids.LAVA, 1);
                }
            }
        }
    }

    private static Volcano volcanoAt(long seed, int x, int z) {
        int cellX = fastFloor(x / MoonBiomeSource.SCORCHED_REGION_CELL_SIZE);
        int cellZ = fastFloor(z / MoonBiomeSource.SCORCHED_REGION_CELL_SIZE);
        Volcano nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (int offsetX = -1; offsetX <= 1; offsetX++) {
            for (int offsetZ = -1; offsetZ <= 1; offsetZ++) {
                MoonBiomeSource.ScorchedRegion region = MoonBiomeSource.scorchedRegionForCell(
                        MoonBiomeSource.DEFAULT_BIOME_NOISE_SEED, cellX + offsetX, cellZ + offsetZ);
                if (region == null) {
                    continue;
                }
                long placementHash = mix64(region.hash() ^ seed ^ VOLCANO_SALT);
                Volcano candidate = Volcano.from(region, placementHash);
                double distance = candidate.distance(x, z);
                if (distance <= candidate.radius() && distance < nearestDistance) {
                    nearest = candidate;
                    nearestDistance = distance;
                }
            }
        }
        return nearest;
    }

    private static boolean isVolcanoReplaceable(BlockState state) {
        return state.is(NFContent.MOON_ROCK.get())
                || state.is(NFContent.MOON_SAND.get())
                || state.is(NFContent.ANCIENT_MOON_ROCK.get())
                || state.is(Blocks.BASALT)
                || state.is(Blocks.MAGMA_BLOCK)
                || state.is(Blocks.LAVA);
    }

    private record Volcano(long hash, double centerX, double centerZ, double radius,
                            double height, double flowPhase, int flowCount) {
        static Volcano from(MoonBiomeSource.ScorchedRegion region, long hash) {
            double radius = VOLCANO_MIN_RADIUS + unit(mix64(hash + 6L)) * VOLCANO_RADIUS_RANGE;
            double maxOffset = Math.max(0.0D, region.radius() - radius - 16.0D);
            double offset = unit(mix64(hash + 10L)) * maxOffset;
            double angle = unit(mix64(hash + 11L)) * Math.PI * 2.0D;
            return new Volcano(
                    hash,
                    region.centerX() + Math.cos(angle) * offset,
                    region.centerZ() + Math.sin(angle) * offset,
                    radius,
                    VOLCANO_MIN_HEIGHT + unit(mix64(hash + 7L)) * VOLCANO_HEIGHT_RANGE,
                    unit(mix64(hash + 8L)) * Math.PI * 2.0D,
                    2 + (int) (unit(mix64(hash + 9L)) * 3.0D)
            );
        }

        double distance(int x, int z) {
            return Math.hypot(x - this.centerX, z - this.centerZ);
        }

        double heightAt(int x, int z) {
            double normalized = this.distance(x, z) / this.radius;
            if (normalized >= 1.0D) {
                return 0.0D;
            }
            double cone = Math.pow(1.0D - normalized, 1.15D) * this.height;
            double caldera = normalized < CALDERA_RADIUS
                    ? this.height * 0.48D * Math.pow(1.0D - normalized / CALDERA_RADIUS, 0.75D)
                    : 0.0D;
            double rim = this.height * 0.13D * Math.exp(-Math.pow((normalized - 0.35D) / 0.038D, 2.0D));
            double nearestFlow = nearestFlowAngle(x, z);
            double angleDelta = angularDistance(Math.atan2(z - this.centerZ, x - this.centerX), nearestFlow);
            double distance = Math.max(1.0D, normalized * this.radius);
            double channelMask = Math.exp(-Math.pow(angleDelta / (5.5D / distance), 2.0D));
            double outletNotch = this.height * 0.14D * channelMask
                    * Math.exp(-Math.pow((normalized - 0.35D) / 0.06D, 2.0D));
            double channel = this.height * 0.12D * channelMask
                    * smoothStep(0.27D, 0.40D, normalized)
                    * (1.0D - smoothStep(0.90D, 0.99D, normalized));
            return Math.max(0.0D, cone - caldera + rim - outletNotch - channel);
        }

        boolean isLavaPool(int x, int z) {
            return this.distance(x, z) / this.radius <= CALDERA_LAVA_RADIUS;
        }

        boolean isLavaOutlet(int x, int z) {
            double normalized = this.distance(x, z) / this.radius;
            if (normalized < 0.32D || normalized > 0.37D) {
                return false;
            }
            double angle = Math.atan2(z - this.centerZ, x - this.centerX);
            double angularTolerance = 2.2D / Math.max(1.0D, normalized * this.radius);
            for (int flow = 0; flow < this.flowCount; flow++) {
                double flowAngle = this.flowPhase + Math.PI * 2.0D * flow / this.flowCount;
                if (angularDistance(angle, flowAngle) <= angularTolerance) {
                    return true;
                }
            }
            return false;
        }

        private double nearestFlowAngle(int x, int z) {
            double angle = Math.atan2(z - this.centerZ, x - this.centerX);
            double nearest = this.flowPhase;
            double nearestDelta = Double.POSITIVE_INFINITY;
            for (int flow = 0; flow < this.flowCount; flow++) {
                double candidate = this.flowPhase + Math.PI * 2.0D * flow / this.flowCount;
                double delta = angularDistance(angle, candidate);
                if (delta < nearestDelta) {
                    nearest = candidate;
                    nearestDelta = delta;
                }
            }
            return nearest;
        }
    }

    private static double angularDistance(double first, double second) {
        double difference = Math.IEEEremainder(first - second, Math.PI * 2.0D);
        return Math.abs(difference);
    }

    private static double smoothStep(double edge0, double edge1, double value) {
        double t = Math.max(0.0D, Math.min(1.0D, (value - edge0) / (edge1 - edge0)));
        return t * t * (3.0D - 2.0D * t);
    }

    private static BlockState craterLavaState(long craterHash, int x, int z, double distance, boolean giant) {
        // Fill the established crater bowl, then add an outer lava moat only to
        // the rare 128–192 block basins.
        if (distance < 0.84D) {
            return unit(hash(craterHash ^ 0x7A91_C45E_02D6_B38FL, x, z)) < 0.22D
                    ? Blocks.MAGMA_BLOCK.defaultBlockState()
                    : Blocks.LAVA.defaultBlockState();
        }
        if (giant && ((distance >= 0.96D && distance < 0.99D) || (distance >= 1.12D && distance < 1.15D))) {
            return Blocks.MAGMA_BLOCK.defaultBlockState();
        }
        if (giant && distance >= 0.99D && distance < 1.12D) {
            return Blocks.LAVA.defaultBlockState();
        }
        return null;
    }

    private static boolean isNaturalLunarSurface(BlockState state) {
        return state.is(NFContent.MOON_ROCK.get())
                || state.is(NFContent.MOON_SAND.get())
                || state.is(NFContent.ANCIENT_MOON_ROCK.get())
                || state.is(Blocks.BASALT)
                || state.is(Blocks.MAGMA_BLOCK);
    }

    private static int fastFloor(double value) {
        int integer = (int) value;
        return value < integer ? integer - 1 : integer;
    }

    private static long hash(long seed, int x, int z) {
        return mix64(seed ^ (long) x * 0x632BE59BD9B4E019L ^ (long) z * 0x9E3779B97F4A7C15L);
    }

    private static long mix64(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    private static double unit(long hash) {
        return (hash >>> 11) * 0x1.0p-53;
    }
}
