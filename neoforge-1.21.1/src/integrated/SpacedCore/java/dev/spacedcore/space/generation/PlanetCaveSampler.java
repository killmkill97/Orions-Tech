package dev.spacedcore.space.generation;

/** Samples the type-specific three-dimensional cave field for a planet. */
final class PlanetCaveSampler {
    private static final long LARGE = 0x36D8B4F1A9C2570EL;
    private static final long DETAIL = 0x7A1C95E3D42B680FL;
    private static final long NOODLE_A = 0x19E6C40A7D53B28FL;
    private static final long NOODLE_B = 0x5CB2A813E97D406FL;
    private static final long VERTICAL_FADE = 0x6F03D972A4C81B5EL;

    private PlanetCaveSampler() {
    }

    static boolean isCave(
            PlanetGenerationSettings settings,
            PlanetTerrainRouter router,
            boolean lunarSurface,
            int x,
            int y,
            int z,
            int surfaceHeight,
            int minimumY
    ) {
        if (!router.generatesTerrain() || router.caveStyle() == PlanetCaveStyle.VOID) {
            return false;
        }

        int aboveBottom = y - minimumY;
        int belowSurface = surfaceHeight - y;
        if (aboveBottom < 6 || belowSurface < 5) {
            return false;
        }

        PlanetTypeDefinition type = PlanetTypes.get(settings.type());
        double density = clamp01(settings.parameter(PlanetGenerationSettings.CAVE_DENSITY, type.caveDensity())
                * router.caveMultiplier());
        if (density <= 0.001D) {
            return false;
        }

        long seed = settings.seed();
        boolean cave = lunarSurface
                ? lunarNoodle(seed, density, x, y, z)
                : switch (router.caveStyle()) {
                    case ROCKY -> rocky(seed, density, x, y, z);
                    case MARS_CHEESE -> marsCheese(seed, density, x, y, z);
                    case NOODLE -> noodle(seed, density, x, y, z, 0.175D, 30.0D, 20.0D);
                    case LARGE -> large(seed, density, x, y, z, 0.29D, 68.0D, 45.0D);
                    case VOLCANIC_CHEESE -> cheese(seed ^ 0x21A7D9C45E803B6FL, density, x, y, z, 11.5D, 8.5D, 0.37D);
                    case OCEANIC -> large(seed ^ 0x4D17A8C263E95B0FL, density, x, y, z, 0.61D, 118.0D, 68.0D);
                    case LAYERED_ICY -> layeredIcy(seed, density, x, y, z);
                    case CRATERED_CHEESE -> cheese(seed ^ 0x78C2E419A50D36BFL, density, x, y, z, 7.0D, 5.5D, 0.18D);
                    case METALLIC -> metallic(seed, density, x, y, z);
                    case TOXIC -> toxic(seed, density, x, y, z);
                    case VOID -> false;
                };
        if (!cave) {
            return false;
        }

        // Coherent tapering prevents caves from slicing through the surface or
        // turning the randomized bedrock skirt into isolated floating pixels.
        double bottomFade = clamp01((aboveBottom - 5.0D) / 8.0D);
        double surfaceFade = clamp01((belowSurface - 4.0D) / 9.0D);
        double fade = Math.min(bottomFade, surfaceFade);
        if (fade >= 0.999D) {
            return true;
        }
        double gate = PlanetNoise.value3D(seed ^ VERTICAL_FADE, x / 9.0D, y / 7.0D, z / 9.0D);
        return gate <= fade * 2.0D - 1.0D;
    }

    /** A mostly connected, thin lunar network with only occasional wider rooms. */
    private static boolean lunarNoodle(long seed, double density, int x, int y, int z) {
        boolean primary = noodle(seed ^ NOODLE_A, density, x, y, z, 0.14D, 44.0D, 28.0D);
        boolean secondary = noodle(seed ^ NOODLE_B, density, x, y, z, 0.105D, 30.0D, 19.0D);
        // Keep large chambers uncommon: they act as junctions rather than the
        // dominant cave shape requested for the Moon.
        boolean rareChamber = large(seed ^ LARGE, density * 0.45D, x, y, z, 0.60D, 76.0D, 34.0D)
                && PlanetNoise.value2D(seed ^ VERTICAL_FADE, x / 96.0D, z / 96.0D) > 0.20D;
        return primary || secondary || rareChamber;
    }

    private static boolean rocky(long seed, double density, int x, int y, int z) {
        double cheese = PlanetNoise.fractal3D(seed ^ LARGE, x, y, z, 50.0D, 36.0D, 2);
        boolean chamber = cheese > 0.46D - density * 0.36D;
        return chamber || noodle(seed ^ DETAIL, density, x, y, z, 0.105D, 38.0D, 27.0D);
    }

    /** Retains the Moon's connected tunnels but gives Mars substantially more broad chambers. */
    private static boolean marsCheese(long seed, double density, int x, int y, int z) {
        boolean lunarLikeTunnels = lunarNoodle(seed ^ 0x3C75A1D9E6204B8FL, density * 0.82D, x, y, z);
        boolean broadChamber = large(
                seed ^ 0x58C10F3A7D92E64BL,
                density * 1.20D,
                x,
                y,
                z,
                0.48D,
                92.0D,
                54.0D
        );
        boolean giantChamber = large(
                seed ^ 0x17D5C93A6E204B8FL,
                density * 0.86D,
                x,
                y,
                z,
                0.70D,
                146.0D,
                78.0D
        );
        return lunarLikeTunnels || broadChamber || giantChamber;
    }

    private static boolean large(
            long seed,
            double density,
            int x,
            int y,
            int z,
            double threshold,
            double horizontalScale,
            double verticalScale
    ) {
        double field = PlanetNoise.fractal3D(seed ^ LARGE, x, y, z, horizontalScale, verticalScale, 2);
        return field > threshold - density * 0.34D;
    }

    private static boolean cheese(
            long seed,
            double density,
            int x,
            int y,
            int z,
            double horizontalScale,
            double verticalScale,
            double threshold
    ) {
        double primary = PlanetNoise.value3D(seed, x / horizontalScale, y / verticalScale, z / horizontalScale);
        double rounding = PlanetNoise.value3D(
                seed ^ DETAIL,
                x / (horizontalScale * 1.7D),
                y / (verticalScale * 1.7D),
                z / (horizontalScale * 1.7D)
        );
        return primary * 0.78D + rounding * 0.22D > threshold - density * 0.28D;
    }

    private static boolean noodle(
            long seed,
            double density,
            int x,
            int y,
            int z,
            double baseWidth,
            double horizontalScale,
            double verticalScale
    ) {
        double first = Math.abs(PlanetNoise.value3D(
                seed ^ NOODLE_A,
                x / horizontalScale,
                y / verticalScale,
                z / horizontalScale
        ));
        double second = Math.abs(PlanetNoise.value3D(
                seed ^ NOODLE_B,
                x / (horizontalScale * 0.82D),
                y / (verticalScale * 1.17D),
                z / (horizontalScale * 1.09D)
        ));
        return first + second < baseWidth + density * 0.24D;
    }

    private static boolean layeredIcy(long seed, double density, int x, int y, int z) {
        if (!large(seed ^ 0x43B96DE12A70C85FL, density, x, y, z, 0.34D, 55.0D, 38.0D)) {
            return false;
        }
        int phase = (int) Math.round(PlanetNoise.value2D(seed ^ DETAIL, x / 44.0D, z / 44.0D) * 3.0D);
        int layer = Math.floorMod(y + phase, 13);
        boolean shelf = layer <= 1
                && PlanetNoise.value2D(seed ^ NOODLE_A, x / 36.0D, z / 36.0D) > -0.45D;
        return !shelf;
    }

    private static boolean metallic(long seed, double density, int x, int y, int z) {
        // Large chambers dominate the carved volume; noodles provide roughly
        // the remaining 30 percent of the visual cave network.
        return large(seed ^ 0x17D5C93A6E204B8FL, density, x, y, z, 0.27D, 72.0D, 46.0D)
                || noodle(seed ^ 0x6A4E208F91D73C5BL, density, x, y, z, 0.085D, 34.0D, 23.0D);
    }

    private static boolean toxic(long seed, double density, int x, int y, int z) {
        // The inverse blend of metallic: broad rooms are uncommon while the
        // connected noodle field makes up most of the network.
        return large(seed ^ 0x2B80F6C14D93A75EL, density, x, y, z, 0.57D, 78.0D, 48.0D)
                || noodle(seed ^ 0x75C1A930E4B62D8FL, density, x, y, z, 0.205D, 29.0D, 19.0D);
    }

    private static double clamp01(double value) {
        return Math.max(0.0D, Math.min(1.0D, value));
    }
}
