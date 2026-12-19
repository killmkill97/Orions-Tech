package dev.spacedcore.space.generation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

/**
 * Immutable world-generation input stored on a planet. Unknown numeric parameters are preserved,
 * allowing future generators to add parameters without changing the save container format.
 */
public final class PlanetGenerationSettings {
    /**
     * Codec-only fallback for worlds created before every planet owned a dedicated profile.
     * New dynamic dimensions always serialize their real immutable profile.
     */
    public static final PlanetGenerationSettings LEGACY_CODEC_FALLBACK = legacy(
            "legacy_shared_planet_dimension",
            1_000,
            15,
            0
    );

    public static final Codec<PlanetGenerationSettings> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("type").forGetter(PlanetGenerationSettings::type),
            Codec.LONG.fieldOf("seed").forGetter(PlanetGenerationSettings::seed),
            ResourceLocation.CODEC.fieldOf("ore_profile").forGetter(PlanetGenerationSettings::oreProfile),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE)
                    .fieldOf("parameters")
                    .forGetter(PlanetGenerationSettings::parameters)
    ).apply(instance, PlanetGenerationSettings::new));

    public static final String BASE_HEIGHT = "baseHeight";
    public static final String TERRAIN_SCALE = "terrainScale";
    public static final String ROUGHNESS = "roughness";
    public static final String EROSION = "erosion";
    public static final String SEA_LEVEL = "seaLevel";
    public static final String CAVE_DENSITY = "caveDensity";
    public static final String CRATER_FREQUENCY = "craterFrequency";
    public static final String VOLCANISM = "volcanism";
    public static final String GRAVITY = "gravity";
    public static final String TEMPERATURE = "temperature";
    public static final String ATMOSPHERE = "atmosphere";
    /** Marks the statically-defined Moon profile for lunar-only terrain shaping. */
    public static final String LUNAR_SURFACE = "lunarSurface";

    private final ResourceLocation type;
    private final long seed;
    private final ResourceLocation oreProfile;
    private final Map<String, Double> parameters;

    public PlanetGenerationSettings(
            ResourceLocation type,
            long seed,
            ResourceLocation oreProfile,
            Map<String, Double> parameters
    ) {
        this.type = type == null ? PlanetTypes.ROCKY.id() : type;
        this.seed = seed;
        this.oreProfile = oreProfile == null
                ? ResourceLocation.fromNamespaceAndPath("orionstech", "balanced")
                : oreProfile;
        Map<String, Double> sanitized = new LinkedHashMap<>();
        if (parameters != null) {
            parameters.forEach((key, value) -> {
                if (key != null && !key.isBlank() && value != null && Double.isFinite(value)) {
                    sanitized.put(key, value);
                }
            });
        }
        this.parameters = Map.copyOf(sanitized);
    }

    public static PlanetGenerationSettings random(
            RandomSource random,
            PlanetTypeDefinition type,
            int gravityMilliG,
            int temperatureCelsius,
            int oxygenPermille,
            Map<String, Integer> minerals
    ) {
        Map<String, Double> parameters = new LinkedHashMap<>();
        parameters.put(BASE_HEIGHT, type.baseHeight() + random.nextDouble() * 16.0D - 8.0D);
        parameters.put(TERRAIN_SCALE, 0.78D + random.nextDouble() * 0.70D);
        parameters.put(ROUGHNESS, clamp01(type.roughness() + random.nextDouble() * 0.24D - 0.12D));
        parameters.put(EROSION, clamp01(type.erosion() + random.nextDouble() * 0.24D - 0.12D));
        parameters.put(SEA_LEVEL, type.seaLevel() + random.nextDouble() * 8.0D - 4.0D);
        parameters.put(CAVE_DENSITY, clamp01(type.caveDensity() + random.nextDouble() * 0.18D - 0.09D));
        parameters.put(CRATER_FREQUENCY, clamp01(type.craterFrequency() + random.nextDouble() * 0.16D - 0.08D));
        parameters.put(VOLCANISM, clamp01(type.volcanism() + random.nextDouble() * 0.16D - 0.08D));
        parameters.put(GRAVITY, gravityMilliG / 1_000.0D);
        parameters.put(TEMPERATURE, (double) temperatureCelsius);
        parameters.put(ATMOSPHERE, oxygenPermille / 1_000.0D);
        return new PlanetGenerationSettings(type.id(), random.nextLong(), oreProfile(minerals), parameters);
    }

    public static PlanetGenerationSettings legacy(String stableName, int gravityMilliG, int temperatureCelsius, int oxygenPermille) {
        long seed = mix64(stableName == null ? 0L : stableName.hashCode());
        PlanetTypeDefinition type = PlanetTypes.ROCKY;
        Map<String, Double> parameters = new LinkedHashMap<>();
        parameters.put(BASE_HEIGHT, type.baseHeight());
        parameters.put(TERRAIN_SCALE, 1.0D);
        parameters.put(ROUGHNESS, type.roughness());
        parameters.put(EROSION, type.erosion());
        parameters.put(SEA_LEVEL, type.seaLevel());
        parameters.put(CAVE_DENSITY, type.caveDensity());
        parameters.put(CRATER_FREQUENCY, type.craterFrequency());
        parameters.put(VOLCANISM, type.volcanism());
        parameters.put(GRAVITY, gravityMilliG / 1_000.0D);
        parameters.put(TEMPERATURE, (double) temperatureCelsius);
        parameters.put(ATMOSPHERE, oxygenPermille / 1_000.0D);
        return new PlanetGenerationSettings(
                type.id(),
                seed,
                ResourceLocation.fromNamespaceAndPath("orionstech", "balanced"),
                parameters
        );
    }

    public ResourceLocation type() {
        return this.type;
    }

    public long seed() {
        return this.seed;
    }

    public ResourceLocation oreProfile() {
        return this.oreProfile;
    }

    public Map<String, Double> parameters() {
        return this.parameters;
    }

    public double parameter(String key, double fallback) {
        return this.parameters.getOrDefault(key, fallback);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Type", this.type.toString());
        tag.putLong("Seed", this.seed);
        tag.putString("OreProfile", this.oreProfile.toString());
        CompoundTag parametersTag = new CompoundTag();
        this.parameters.forEach(parametersTag::putDouble);
        tag.put("Parameters", parametersTag);
        return tag;
    }

    public static PlanetGenerationSettings load(CompoundTag tag, PlanetGenerationSettings fallback) {
        if (tag == null || tag.isEmpty()) {
            return fallback;
        }
        ResourceLocation type = safeId(tag.getString("Type"), fallback.type());
        ResourceLocation oreProfile = safeId(tag.getString("OreProfile"), fallback.oreProfile());
        Map<String, Double> parameters = new LinkedHashMap<>();
        CompoundTag parametersTag = tag.getCompound("Parameters");
        for (String key : parametersTag.getAllKeys()) {
            double value = parametersTag.getDouble(key);
            if (Double.isFinite(value)) {
                parameters.put(key, value);
            }
        }
        fallback.parameters().forEach(parameters::putIfAbsent);
        return new PlanetGenerationSettings(type, tag.contains("Seed") ? tag.getLong("Seed") : fallback.seed(), oreProfile, parameters);
    }

    private static ResourceLocation oreProfile(Map<String, Integer> minerals) {
        String richest = "balanced";
        int abundance = 0;
        if (minerals != null) {
            for (Map.Entry<String, Integer> entry : minerals.entrySet()) {
                if (entry.getValue() != null && entry.getValue() > abundance) {
                    abundance = entry.getValue();
                    richest = entry.getKey() + "_rich";
                }
            }
        }
        return ResourceLocation.fromNamespaceAndPath("orionstech", richest);
    }

    private static ResourceLocation safeId(String value, ResourceLocation fallback) {
        ResourceLocation parsed = ResourceLocation.tryParse(value);
        return parsed == null ? fallback : parsed;
    }

    private static double clamp01(double value) {
        return Math.max(0.0D, Math.min(1.0D, value));
    }

    private static long mix64(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }
}
