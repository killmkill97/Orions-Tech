package dev.spacedcore.space.generation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/** Selects broad, rare Mars biome regions from a stable world-generation seed. */
public final class MarsBiomeSource extends BiomeSource {
    public static final long DEFAULT_BIOME_NOISE_SEED = 876543210987654321L;
    private static final long REGION_SALT = 0x39D7_12A6_5CE4_B80FL;
    private static final long EDGE_SALT = 0xA9C4_6731_0E5B_D28FL;
    private static final int REGION_CELL_SIZE = 1_800;
    private static final double REGION_CHANCE = 0.28D;
    private static final double TERRAIN_TRANSITION_WIDTH = 192.0D;

    public static final MapCodec<MarsBiomeSource> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Biome.CODEC.fieldOf("mars").forGetter(source -> source.marsBiome),
            Biome.CODEC.optionalFieldOf("great_land")
                    .forGetter(source -> source.greatLandBiome == source.marsBiome
                            ? Optional.empty() : Optional.of(source.greatLandBiome)),
            Biome.CODEC.optionalFieldOf("frozen_land")
                    .forGetter(source -> source.frozenLandBiome == source.marsBiome
                            ? Optional.empty() : Optional.of(source.frozenLandBiome)),
            Codec.LONG.optionalFieldOf("biome_noise_seed", DEFAULT_BIOME_NOISE_SEED)
                    .forGetter(source -> source.biomeNoiseSeed)
    ).apply(instance, MarsBiomeSource::new));

    private final Holder<Biome> marsBiome;
    private final Holder<Biome> greatLandBiome;
    private final Holder<Biome> frozenLandBiome;
    private final long biomeNoiseSeed;

    public MarsBiomeSource(
            Holder<Biome> marsBiome,
            Optional<Holder<Biome>> greatLandBiome,
            Optional<Holder<Biome>> frozenLandBiome,
            long biomeNoiseSeed
    ) {
        this.marsBiome = marsBiome;
        this.greatLandBiome = greatLandBiome.orElse(marsBiome);
        this.frozenLandBiome = frozenLandBiome.orElse(marsBiome);
        this.biomeNoiseSeed = biomeNoiseSeed;
    }

    public long biomeNoiseSeed() {
        return this.biomeNoiseSeed;
    }

    public static Region regionAt(long seed, int blockX, int blockZ) {
        int cellX = Math.floorDiv(blockX, REGION_CELL_SIZE);
        int cellZ = Math.floorDiv(blockZ, REGION_CELL_SIZE);
        double edgeWarp = PlanetNoise.value2D(seed ^ EDGE_SALT, blockX / 128.0D, blockZ / 128.0D) * 12.0D;
        MarsRegion nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (int offsetX = -1; offsetX <= 1; offsetX++) {
            for (int offsetZ = -1; offsetZ <= 1; offsetZ++) {
                MarsRegion candidate = regionForCell(seed, cellX + offsetX, cellZ + offsetZ);
                if (candidate == null) {
                    continue;
                }
                double distance = Math.hypot(blockX - candidate.centerX(), blockZ - candidate.centerZ());
                if (distance <= candidate.radius() + edgeWarp && distance < nearestDistance) {
                    nearest = candidate;
                    nearestDistance = distance;
                }
            }
        }
        return nearest == null ? Region.MARS : nearest.region();
    }

    /**
     * Returns a continuous terrain blend around rare-biome borders. Biome IDs
     * remain crisp; only the sampled ground height fades over a broad border.
     */
    public static TerrainBlend terrainBlendAt(long seed, int blockX, int blockZ) {
        int cellX = Math.floorDiv(blockX, REGION_CELL_SIZE);
        int cellZ = Math.floorDiv(blockZ, REGION_CELL_SIZE);
        double edgeWarp = PlanetNoise.value2D(seed ^ EDGE_SALT, blockX / 128.0D, blockZ / 128.0D) * 12.0D;
        MarsRegion containing = null;
        double containingDistance = Double.MAX_VALUE;
        MarsRegion nearestBorder = null;
        double nearestBorderSignedDistance = -Double.MAX_VALUE;

        for (int offsetX = -1; offsetX <= 1; offsetX++) {
            for (int offsetZ = -1; offsetZ <= 1; offsetZ++) {
                MarsRegion candidate = regionForCell(seed, cellX + offsetX, cellZ + offsetZ);
                if (candidate == null) {
                    continue;
                }
                double distance = Math.hypot(blockX - candidate.centerX(), blockZ - candidate.centerZ());
                double signedBorderDistance = candidate.radius() + edgeWarp - distance;
                if (signedBorderDistance >= 0.0D && distance < containingDistance) {
                    containing = candidate;
                    containingDistance = distance;
                }
                if (signedBorderDistance > nearestBorderSignedDistance) {
                    nearestBorder = candidate;
                    nearestBorderSignedDistance = signedBorderDistance;
                }
            }
        }

        MarsRegion blendRegion = containing != null ? containing : nearestBorder;
        double signedDistance = containing != null ? containing.radius() + edgeWarp
                - Math.hypot(blockX - containing.centerX(), blockZ - containing.centerZ())
                : nearestBorderSignedDistance;
        if (blendRegion == null || signedDistance <= -TERRAIN_TRANSITION_WIDTH) {
            return new TerrainBlend(Region.MARS, 0.0D);
        }

        double progress = clamp((signedDistance + TERRAIN_TRANSITION_WIDTH)
                / (TERRAIN_TRANSITION_WIDTH * 2.0D), 0.0D, 1.0D);
        double weight = progress * progress * (3.0D - 2.0D * progress);
        return new TerrainBlend(blendRegion.region(), weight);
    }

    @Override
    protected MapCodec<? extends BiomeSource> codec() {
        return CODEC;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return Stream.of(this.marsBiome, this.greatLandBiome, this.frozenLandBiome).distinct();
    }

    @Override
    public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ, Climate.Sampler sampler) {
        int blockX = QuartPos.toBlock(quartX);
        int blockZ = QuartPos.toBlock(quartZ);
        return switch (regionAt(this.biomeNoiseSeed, blockX, blockZ)) {
            case GREAT_LAND -> this.greatLandBiome;
            case FROZEN_LAND -> this.frozenLandBiome;
            case MARS -> this.marsBiome;
        };
    }

    private static MarsRegion regionForCell(long seed, int cellX, int cellZ) {
        long hash = mix64(seed ^ REGION_SALT ^ (long) cellX * 0x632BE59BD9B4E019L
                ^ (long) cellZ * 0x9E3779B97F4A7C15L);
        if (unit(mix64(hash + 1L)) >= REGION_CHANCE) {
            return null;
        }
        Region region = unit(mix64(hash + 5L)) < 0.5D ? Region.GREAT_LAND : Region.FROZEN_LAND;
        double centerX = (cellX + unit(mix64(hash + 2L))) * REGION_CELL_SIZE;
        double centerZ = (cellZ + unit(mix64(hash + 3L))) * REGION_CELL_SIZE;
        double radius = 256.0D + unit(mix64(hash + 4L)) * 256.0D;
        return new MarsRegion(region, centerX, centerZ, radius);
    }

    private static long mix64(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    private static double unit(long hash) {
        return (hash >>> 11) * 0x1.0p-53;
    }

    public enum Region {
        MARS,
        GREAT_LAND,
        FROZEN_LAND
    }

    public record TerrainBlend(Region region, double weight) {
    }

    private record MarsRegion(Region region, double centerX, double centerZ, double radius) {
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
