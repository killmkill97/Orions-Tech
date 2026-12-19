package dev.spacedcore.space.generation;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/** Selects continuous lunar regions without splitting biomes on a world-axis boundary. */
public final class MoonBiomeSource extends BiomeSource {
    static final long DEFAULT_BIOME_NOISE_SEED = 1_844_674_407_370_955_161L;
    private static final long BROAD_NOISE_SALT = 0x4B1D_37A5_CE92_601FL;
    private static final long DETAIL_NOISE_SALT = 0x76E3_0FC8_1A59_BD42L;
    private static final double FAR_SIDE_THRESHOLD = 0.12D;
    private static final double SCORCHED_SELECTOR_THRESHOLD = -1.5D;
    private static final long SCORCHED_REGION_SALT = 0x61C8_4F29_A7D3_50BEL;
    private static final long SCORCHED_EDGE_SALT = 0x2D75_B906_C4EA_138FL;
    static final double SCORCHED_REGION_CELL_SIZE = 1_800.0D;
    private static final double SCORCHED_REGION_CHANCE = 0.28D;

    public static final MapCodec<MoonBiomeSource> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Biome.CODEC.fieldOf("moon").forGetter(source -> source.moonBiome),
            Biome.CODEC.fieldOf("moon_back").forGetter(source -> source.moonBackBiome),
            Biome.CODEC.optionalFieldOf("scorched_wastes")
                    .forGetter(source -> source.scorchedWastesBiome == source.moonBiome
                            ? Optional.empty()
                            : Optional.of(source.scorchedWastesBiome)),
            Codec.LONG.optionalFieldOf("biome_noise_seed", DEFAULT_BIOME_NOISE_SEED)
                    .forGetter(source -> source.biomeNoiseSeed)
    ).apply(instance, MoonBiomeSource::new));

    private final Holder<Biome> moonBiome;
    private final Holder<Biome> moonBackBiome;
    private final Holder<Biome> scorchedWastesBiome;
    private final long biomeNoiseSeed;

    public MoonBiomeSource(
            Holder<Biome> moonBiome,
            Holder<Biome> moonBackBiome,
            Optional<Holder<Biome>> scorchedWastesBiome,
            long biomeNoiseSeed
    ) {
        this.moonBiome = moonBiome;
        this.moonBackBiome = moonBackBiome;
        this.scorchedWastesBiome = scorchedWastesBiome.orElse(moonBiome);
        this.biomeNoiseSeed = biomeNoiseSeed;
    }

    /** Returns true when the shared broad lunar biome field selects the far side. */
    public static boolean isBackSide(long seed, int blockX, int blockZ) {
        return sampleBiomeNoise(seed, blockX, blockZ) > FAR_SIDE_THRESHOLD;
    }

    /** Samples broad regions with softened, smaller-scale border variation. */
    public static double sampleBiomeNoise(long seed, int blockX, int blockZ) {
        double broad = PlanetNoise.value2D(seed ^ BROAD_NOISE_SALT, blockX / 720.0D, blockZ / 720.0D);
        double detail = PlanetNoise.value2D(seed ^ DETAIL_NOISE_SALT, blockX / 180.0D, blockZ / 180.0D);
        return broad * 0.84D + detail * 0.16D;
    }

    /**
     * Selects rare, broad scorched regions independently of the front/back field.
     * Their circular footprint is 512–1024 blocks across, with a small noise warp
     * so the edge does not read as a perfect circle.
     */
    public static boolean isScorchedWastes(long seed, int blockX, int blockZ) {
        int cellX = fastFloor(blockX / SCORCHED_REGION_CELL_SIZE);
        int cellZ = fastFloor(blockZ / SCORCHED_REGION_CELL_SIZE);
        double edgeWarp = PlanetNoise.value2D(seed ^ SCORCHED_EDGE_SALT, blockX / 128.0D, blockZ / 128.0D) * 12.0D;
        for (int offsetX = -1; offsetX <= 1; offsetX++) {
            for (int offsetZ = -1; offsetZ <= 1; offsetZ++) {
                int candidateX = cellX + offsetX;
                int candidateZ = cellZ + offsetZ;
                ScorchedRegion region = scorchedRegionForCell(seed, candidateX, candidateZ);
                if (region == null) {
                    continue;
                }
                if (Math.hypot(blockX - region.centerX(), blockZ - region.centerZ()) <= region.radius() + edgeWarp) {
                    return true;
                }
            }
        }
        return false;
    }

    static ScorchedRegion scorchedRegionForCell(long seed, int cellX, int cellZ) {
        long hash = hash(seed ^ SCORCHED_REGION_SALT, cellX, cellZ);
        if (unit(mix64(hash + 1L)) >= SCORCHED_REGION_CHANCE) {
            return null;
        }
        double centerX = (cellX + unit(mix64(hash + 2L))) * SCORCHED_REGION_CELL_SIZE;
        double centerZ = (cellZ + unit(mix64(hash + 3L))) * SCORCHED_REGION_CELL_SIZE;
        double radius = 256.0D + unit(mix64(hash + 4L)) * 256.0D;
        return new ScorchedRegion(hash, centerX, centerZ, radius);
    }

    record ScorchedRegion(long hash, double centerX, double centerZ, double radius) {
    }

    /** Encodes the third biome in the shared climate field without changing front/back terrain noise. */
    public static double sampleBiomeSelectionNoise(long seed, int blockX, int blockZ) {
        return isScorchedWastes(seed, blockX, blockZ)
                ? -2.0D
                : sampleBiomeNoise(seed, blockX, blockZ);
    }

    @Override
    protected MapCodec<? extends BiomeSource> codec() {
        return CODEC;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return Stream.of(this.moonBiome, this.moonBackBiome, this.scorchedWastesBiome).distinct();
    }

    @Override
    public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
        // The router function samples quart coordinates too. Read its result so
        // data-defined noise settings and this biome source stay in lockstep.
        double routedNoise = Climate.unquantizeCoord(sampler.sample(x, y, z).continentalness());
        if (routedNoise < SCORCHED_SELECTOR_THRESHOLD) {
            return this.scorchedWastesBiome;
        }
        return routedNoise > FAR_SIDE_THRESHOLD ? this.moonBackBiome : this.moonBiome;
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
