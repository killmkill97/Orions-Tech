package dev.spacedcore.space;

import dev.spacedcore.space.generation.PlanetGenerationSettings;
import dev.spacedcore.space.generation.PlanetTypeDefinition;
import dev.spacedcore.space.generation.PlanetTypes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.util.RandomSource;

/**
 * Built-in real-object catalog used by observatory discovery. Sky positions are an
 * azimuthal north-celestial-pole projection: right ascension controls the angle and
 * declination controls distance from the map center. Distances remain separate real
 * light-year values so very remote objects do not destroy the usable map scale.
 */
public final class FixedCelestialCatalog {
    private static final double SKY_RADIUS = 82.0D;
    private static final List<Definition> DEFINITIONS = List.of(
            star("alpha_centauri", 14.660D, -60.83D, 4.37D, StarType.MAIN_SEQUENCE, 0xFFF2C7),
            star("proxima_centauri", 14.496D, -62.68D, 4.246D, StarType.MAIN_SEQUENCE, 0xFF8A65,
                    "Proxima Centauri d", "Proxima Centauri b", "Proxima Centauri c"),
            star("barnards_star", 17.963D, 4.69D, 5.96D, StarType.MAIN_SEQUENCE, 0xFF9B72,
                    "Barnard's Star b"),
            star("wolf_359", 10.940D, 7.01D, 7.86D, StarType.MAIN_SEQUENCE, 0xFF765A),
            star("luytens_star", 7.455D, 5.23D, 12.36D, StarType.MAIN_SEQUENCE, 0xFF8B68,
                    "Luyten b", "Luyten c", "Luyten d", "Luyten e"),
            star("sirius", 6.752D, -16.72D, 8.60D, StarType.MAIN_SEQUENCE, 0xE7F3FF),
            star("epsilon_eridani", 3.549D, -9.46D, 10.50D, StarType.MAIN_SEQUENCE, 0xFFD08A,
                    "Epsilon Eridani b"),
            star("tau_ceti", 1.735D, -15.94D, 11.90D, StarType.MAIN_SEQUENCE, 0xFFF1BA,
                    "Tau Ceti e", "Tau Ceti f"),
            star("61_cygni", 21.115D, 38.75D, 11.40D, StarType.MAIN_SEQUENCE, 0xFFC37A),
            star("lalande_21185", 11.055D, 35.97D, 8.31D, StarType.MAIN_SEQUENCE, 0xFF8762,
                    "Lalande 21185 b"),

            star("betelgeuse", 5.920D, 7.41D, 548.0D, StarType.RED_GIANT, 0xFF6548),
            star("rigel", 5.242D, -8.20D, 860.0D, StarType.BLUE_SUPERGIANT, 0xA8CFFF),
            star("vega", 18.616D, 38.78D, 25.04D, StarType.MAIN_SEQUENCE, 0xDCEBFF),
            star("aldebaran", 4.599D, 16.51D, 65.3D, StarType.RED_GIANT, 0xFF9A55),
            star("antares", 16.490D, -26.43D, 550.0D, StarType.RED_GIANT, 0xFF563F),
            star("arcturus", 14.261D, 19.18D, 36.7D, StarType.RED_GIANT, 0xFFB066),
            star("deneb", 20.691D, 45.28D, 2_615.0D, StarType.BLUE_SUPERGIANT, 0xC6DCFF),
            star("pollux", 7.755D, 28.03D, 33.7D, StarType.RED_GIANT, 0xFFD08A),
            star("capella", 5.278D, 46.00D, 42.9D, StarType.RED_GIANT, 0xFFF1A8),
            star("spica", 13.420D, -11.16D, 250.0D, StarType.BLUE_SUPERGIANT, 0xA9C9FF),

            star("trappist_1", 23.107D, -5.04D, 40.7D, StarType.MAIN_SEQUENCE, 0xFF7257,
                    "TRAPPIST-1 b", "TRAPPIST-1 c", "TRAPPIST-1 d", "TRAPPIST-1 e",
                    "TRAPPIST-1 f", "TRAPPIST-1 g", "TRAPPIST-1 h"),
            star("51_pegasi", 22.957D, 20.77D, 50.9D, StarType.MAIN_SEQUENCE, 0xFFF0B5,
                    "51 Pegasi b"),
            star("kepler_186", 19.904D, 43.96D, 579.0D, StarType.MAIN_SEQUENCE, 0xFFB37A,
                    "Kepler-186 b", "Kepler-186 c", "Kepler-186 d", "Kepler-186 e", "Kepler-186 f"),
            star("kepler_452", 19.735D, 44.28D, 1_799.0D, StarType.MAIN_SEQUENCE, 0xFFF2C9,
                    "Kepler-452 b"),
            star("hd_189733", 20.001D, 22.71D, 64.5D, StarType.MAIN_SEQUENCE, 0xFFD18C,
                    "HD 189733 b"),
            star("hd_209458", 22.052D, 18.88D, 159.0D, StarType.MAIN_SEQUENCE, 0xFFF1C2,
                    "HD 209458 b"),
            star("gliese_581", 15.325D, -7.72D, 20.5D, StarType.MAIN_SEQUENCE, 0xFF8060,
                    "Gliese 581 b", "Gliese 581 c", "Gliese 581 e"),
            star("teegardens_star", 2.887D, 16.88D, 12.5D, StarType.MAIN_SEQUENCE, 0xFF7659,
                    "Teegarden b", "Teegarden c"),

            star("sagittarius_a", 17.761D, -29.01D, 26_673.0D, StarType.BLACK_HOLE, 0x08090D),
            star("cygnus_x_1", 19.973D, 35.20D, 6_070.0D, StarType.BLACK_HOLE, 0x0B0D14),
            star("m87_star", 12.514D, 12.39D, 53_500_000.0D, StarType.BLACK_HOLE, 0x08090D),
            star("crab_nebula", 5.575D, 22.01D, 6_500.0D, StarType.NEBULA, 0xB485D8),
            star("orion_nebula", 5.588D, -5.39D, 1_344.0D, StarType.NEBULA, 0x7F9BD8),
            star("eagle_nebula", 18.313D, -13.81D, 7_000.0D, StarType.NEBULA, 0x8C6FC6),
            star("pleiades", 3.790D, 24.12D, 444.0D, StarType.STAR_CLUSTER, 0xC9E1FF),
            star("hyades", 4.450D, 15.87D, 153.0D, StarType.STAR_CLUSTER, 0xFFE0A8),
            star("omega_centauri", 13.447D, -47.48D, 15_800.0D, StarType.STAR_CLUSTER, 0xFFF0CF),
            star("tarantula_nebula", 5.645D, -69.10D, 161_000.0D, StarType.NEBULA, 0xB66FC9),
            star("carina_nebula", 10.750D, -59.87D, 8_500.0D, StarType.NEBULA, 0x6D9DCF),
            star("pistol_star", 17.770D, -28.83D, 25_000.0D, StarType.BLUE_SUPERGIANT, 0x9EC5FF)
    );
    private static final List<Constellation> CONSTELLATIONS = List.of(
            constellation("orion", 0xB9D8FF, "betelgeuse", "rigel"),
            constellation("winter_triangle", 0xD4E8FF, "betelgeuse", "sirius", "rigel"),
            constellation("southern_beacon", 0xB4E8FF, "alpha_centauri", "proxima_centauri"),
            constellation("cygnus_waypoint", 0xC7D5FF, "deneb", "cygnus_x_1")
    );

    private FixedCelestialCatalog() {
    }

    public static List<Definition> definitions() {
        return DEFINITIONS;
    }

    /** Registered line patterns used by the Moon night-sky renderer. */
    public static List<Constellation> constellations() {
        return CONSTELLATIONS;
    }

    public static boolean isFixedId(String id) {
        return id != null && DEFINITIONS.stream().anyMatch(definition -> definition.id().equals(id));
    }

    public static Optional<Definition> definition(String id) {
        return id == null
                ? Optional.empty()
                : DEFINITIONS.stream().filter(definition -> definition.id().equals(id)).findFirst();
    }

    public static StarSystemData createSystem(Definition definition, double mapX, double mapY) {
        List<PlanetData> planets = createPlanets(definition);
        return new StarSystemData(
                definition.id(),
                planets,
                mapX,
                mapY,
                definition.distanceLightYears(),
                radiusFor(definition),
                massFor(definition),
                definition.color(),
                definition.type(),
                definition.type().defaultComposition(),
                definition.id()
        );
    }

    public static SkyPosition projectedPosition(Definition definition) {
        double rightAscension = Math.toRadians(definition.rightAscensionHours() * 15.0D);
        double radius = (90.0D - definition.declinationDegrees()) / 180.0D * SKY_RADIUS;
        return new SkyPosition(Math.sin(rightAscension) * radius, -Math.cos(rightAscension) * radius);
    }

    private static List<PlanetData> createPlanets(Definition definition) {
        if (definition.planetNames().isEmpty()) {
            return List.of();
        }
        List<PlanetData> result = new ArrayList<>();
        RandomSource random = RandomSource.create(mix64(definition.id().hashCode()));
        double previousDistance = 0.025D + random.nextDouble() * 0.04D;
        for (int index = 0; index < definition.planetNames().size(); index++) {
            String name = definition.planetNames().get(index);
            double distance = index == 0 ? previousDistance : previousDistance * (1.45D + random.nextDouble() * 0.45D);
            previousDistance = distance;
            int gravity = 350 + random.nextInt(1_500);
            int temperature = -170 + random.nextInt(500);
            int oxygen = random.nextInt(260);
            Map<String, Integer> minerals = new LinkedHashMap<>();
            minerals.put("iron", 25 + random.nextInt(76));
            minerals.put("titanium", 15 + random.nextInt(76));
            if (random.nextBoolean()) {
                minerals.put("gold", 10 + random.nextInt(61));
            }
            if (random.nextBoolean()) {
                minerals.put("lithium", 10 + random.nextInt(61));
            }
            PlanetEnvironment environment = PlanetEnvironment.values()[random.nextInt(PlanetEnvironment.values().length)];
            PlanetTypeDefinition type = PlanetTypes.randomLandable(random, environment);
            PlanetGenerationSettings generation = PlanetGenerationSettings.random(
                    random,
                    type,
                    gravity,
                    temperature,
                    oxygen,
                    minerals
            );
            result.add(new PlanetData(
                    name,
                    environment,
                    gravity,
                    temperature,
                    oxygen,
                    minerals,
                    definition.id(),
                    0.35D + random.nextDouble() * 7.0D,
                    distance,
                    29.78D * Math.sqrt(massFor(definition) / Math.max(0.01D, distance)),
                    random.nextDouble() * Math.PI * 2.0D,
                    planetColor(random),
                    generation
            ));
        }
        return List.copyOf(result);
    }

    private static Constellation constellation(String id, int color, String... starIds) {
        return new Constellation(id, List.of(starIds), color);
    }

    private static Definition star(
            String id,
            double rightAscensionHours,
            double declinationDegrees,
            double distanceLightYears,
            StarType type,
            int color,
            String... planetNames
    ) {
        return new Definition(
                id,
                rightAscensionHours,
                declinationDegrees,
                distanceLightYears,
                type,
                color,
                List.of(planetNames)
        );
    }

    private static double massFor(Definition definition) {
        return switch (definition.id()) {
            case "alpha_centauri" -> 2.04D;
            case "proxima_centauri" -> 0.122D;
            case "barnards_star" -> 0.144D;
            case "wolf_359" -> 0.09D;
            case "luytens_star" -> 0.26D;
            case "sirius" -> 2.06D;
            case "epsilon_eridani" -> 0.82D;
            case "tau_ceti" -> 0.78D;
            case "61_cygni" -> 1.33D;
            case "lalande_21185" -> 0.46D;
            case "betelgeuse" -> 16.5D;
            case "rigel" -> 21.0D;
            case "vega" -> 2.14D;
            case "aldebaran" -> 1.16D;
            case "antares" -> 12.0D;
            case "arcturus" -> 1.08D;
            case "deneb" -> 19.0D;
            case "pollux" -> 1.91D;
            case "capella" -> 5.0D;
            case "spica" -> 10.25D;
            case "trappist_1" -> 0.089D;
            case "51_pegasi" -> 1.11D;
            case "kepler_186" -> 0.54D;
            case "kepler_452" -> 1.04D;
            case "hd_189733" -> 0.82D;
            case "hd_209458" -> 1.15D;
            case "gliese_581" -> 0.31D;
            case "teegardens_star" -> 0.09D;
            case "sagittarius_a" -> 4_300_000.0D;
            case "cygnus_x_1" -> 21.0D;
            case "m87_star" -> 6_500_000_000.0D;
            case "pleiades" -> 800.0D;
            case "hyades" -> 400.0D;
            case "omega_centauri" -> 4_000_000.0D;
            case "pistol_star" -> 100.0D;
            default -> massForType(definition.type());
        };
    }

    private static double massForType(StarType type) {
        return switch (type) {
            case BROWN_DWARF -> 0.06D;
            case RED_GIANT -> 4.0D;
            case BLUE_SUPERGIANT -> 25.0D;
            case WHITE_DWARF, BLACK_DWARF -> 0.9D;
            case BLACK_HOLE -> 12.0D;
            case NEUTRON_STAR, MAGNETAR -> 1.5D;
            case SUPERNOVA -> 10.0D;
            case NEBULA -> 12.0D;
            case STAR_CLUSTER -> 50_000.0D;
            default -> 1.0D;
        };
    }

    private static double radiusFor(Definition definition) {
        return switch (definition.id()) {
            case "proxima_centauri", "barnards_star", "wolf_359", "luytens_star",
                    "trappist_1", "gliese_581", "teegardens_star" -> 15.0D;
            case "betelgeuse" -> 95_000.0D;
            case "rigel" -> 8_500.0D;
            case "aldebaran", "arcturus", "pollux", "capella" -> 1_500.0D;
            case "antares" -> 75_000.0D;
            case "deneb" -> 22_000.0D;
            case "pistol_star" -> 30_000.0D;
            default -> radiusForType(definition.type());
        };
    }

    private static double radiusForType(StarType type) {
        return switch (type) {
            case BROWN_DWARF -> 11.0D;
            case RED_GIANT -> 900.0D;
            case BLUE_SUPERGIANT -> 1_800.0D;
            case WHITE_DWARF, BLACK_DWARF -> 1.0D;
            case BLACK_HOLE -> 0.02D;
            case NEUTRON_STAR, MAGNETAR -> 0.002D;
            case SUPERNOVA -> 800.0D;
            case NEBULA -> 12_000.0D;
            case STAR_CLUSTER -> 8_000.0D;
            default -> 109.0D;
        };
    }

    private static int planetColor(RandomSource random) {
        int[] colors = {0xA9A9A9, 0xD9B48F, 0x6FA8DC, 0xC96F4A, 0xD9C29C, 0x78B9C6, 0x547EC7};
        return colors[random.nextInt(colors.length)];
    }

    private static long mix64(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    public record Definition(
            String id,
            double rightAscensionHours,
            double declinationDegrees,
            double distanceLightYears,
            StarType type,
            int color,
            List<String> planetNames
    ) {
        public Definition {
            planetNames = List.copyOf(planetNames);
        }
    }

    public record Constellation(String id, List<String> starIds, int color) {
        public Constellation {
            starIds = List.copyOf(starIds);
            color &= 0xFFFFFF;
        }
    }

    public record SkyPosition(double x, double y) {
    }
}
