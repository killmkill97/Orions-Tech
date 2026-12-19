package dev.spacedcore.space.generation;

import dev.spacedcore.SpacedCore;
import dev.spacedcore.space.PlanetEnvironment;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

/**
 * Extensible prototype registry for broad planet terrain families.
 * A later datapack loader can replace these definitions without changing PlanetData.
 */
public final class PlanetTypes {
    private static final Map<ResourceLocation, PlanetTypeDefinition> DEFINITIONS = new LinkedHashMap<>();

    public static final PlanetTypeDefinition ROCKY = register("rocky", 78, 18, 96, 0.52, 0.34, 62, 0.18, 0.08, 0.02, true);
    public static final PlanetTypeDefinition MARS = register("mars", 76, 42, 154, 0.72, 0.18, -64, 0.32, 0.02, 0.00, true);
    public static final PlanetTypeDefinition FLAT = register("flat", 72, 5, 160, 0.28, 0.78, 60, 0.05, 0.01, 0.00, true);
    public static final PlanetTypeDefinition MOUNTAINOUS = register("mountainous", 86, 54, 128, 0.68, 0.18, 62, 0.22, 0.03, 0.02, true);
    public static final PlanetTypeDefinition VOLCANIC = register("volcanic", 82, 34, 104, 0.76, 0.12, 58, 0.32, 0.05, 0.78, true);
    public static final PlanetTypeDefinition OCEANIC = register("oceanic", 54, 15, 144, 0.38, 0.62, 72, 0.12, 0.02, 0.01, true);
    public static final PlanetTypeDefinition ICY = register("icy", 70, 13, 176, 0.31, 0.71, 64, 0.08, 0.04, 0.00, true);
    public static final PlanetTypeDefinition CRATERED = register("cratered", 76, 12, 132, 0.45, 0.45, 58, 0.10, 0.82, 0.00, true);
    public static final PlanetTypeDefinition METALLIC = register("metallic", 80, 22, 90, 0.62, 0.24, 56, 0.16, 0.16, 0.03, true);
    public static final PlanetTypeDefinition TOXIC = register("toxic", 68, 20, 116, 0.57, 0.32, 69, 0.28, 0.06, 0.18, true);
    public static final PlanetTypeDefinition GAS_GIANT = register("gas_giant", 96, 45, 220, 0.70, 0.12, 90, 0.00, 0.00, 0.55, false);

    private static final List<PlanetTypeDefinition> OVERWORLD_TYPES = List.of(
            ROCKY, FLAT, MOUNTAINOUS, OCEANIC, ICY, CRATERED, METALLIC, TOXIC
    );
    private static final List<PlanetTypeDefinition> NETHER_TYPES = List.of(
            ROCKY, MOUNTAINOUS, VOLCANIC, CRATERED, METALLIC, TOXIC
    );
    private static final List<PlanetTypeDefinition> END_TYPES = List.of(
            ROCKY, FLAT, MOUNTAINOUS, ICY, CRATERED, METALLIC
    );

    private PlanetTypes() {
    }

    public static PlanetTypeDefinition get(ResourceLocation id) {
        return DEFINITIONS.getOrDefault(id, ROCKY);
    }

    public static PlanetTypeDefinition randomLandable(RandomSource random, PlanetEnvironment environment) {
        List<PlanetTypeDefinition> candidates = switch (environment) {
            case NETHER -> NETHER_TYPES;
            case END -> END_TYPES;
            default -> OVERWORLD_TYPES;
        };
        return candidates.get(random.nextInt(candidates.size()));
    }

    public static Map<ResourceLocation, PlanetTypeDefinition> definitions() {
        return Map.copyOf(DEFINITIONS);
    }

    private static PlanetTypeDefinition register(
            String path,
            double baseHeight,
            double terrainAmplitude,
            double horizontalScale,
            double roughness,
            double erosion,
            double seaLevel,
            double caveDensity,
            double craterFrequency,
            double volcanism,
            boolean landable
    ) {
        PlanetTypeDefinition definition = new PlanetTypeDefinition(
                ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, path),
                baseHeight,
                terrainAmplitude,
                horizontalScale,
                roughness,
                erosion,
                seaLevel,
                caveDensity,
                craterFrequency,
                volcanism,
                landable
        );
        DEFINITIONS.put(definition.id(), definition);
        return definition;
    }
}
