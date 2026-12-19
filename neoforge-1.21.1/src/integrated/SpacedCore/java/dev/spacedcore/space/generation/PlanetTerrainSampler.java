package dev.spacedcore.space.generation;

/** Facade used by chunk generation to sample a profile router. */
public final class PlanetTerrainSampler {
    private PlanetTerrainSampler() {
    }

    public static PlanetTerrainRouter router(PlanetGenerationSettings settings) {
        return PlanetTerrainRouters.get(settings.type());
    }

    public static int terrainHeight(PlanetGenerationSettings settings, int blockX, int blockZ) {
        double height = router(settings).sampleHeight(settings, blockX, blockZ);
        return (int) Math.round(Math.max(-48.0D, Math.min(300.0D, height)));
    }

    public static int seaLevel(PlanetGenerationSettings settings) {
        PlanetTypeDefinition type = PlanetTypes.get(settings.type());
        return (int) Math.round(settings.parameter(PlanetGenerationSettings.SEA_LEVEL, type.seaLevel()));
    }

    public static boolean generatesTerrain(PlanetGenerationSettings settings) {
        return router(settings).generatesTerrain();
    }

    public static boolean isCave(
            PlanetGenerationSettings settings,
            int x,
            int y,
            int z,
            int surfaceHeight,
            int minimumY
    ) {
        return isCave(settings, false, x, y, z, surfaceHeight, minimumY);
    }

    public static boolean isCave(
            PlanetGenerationSettings settings,
            boolean lunarSurface,
            int x,
            int y,
            int z,
            int surfaceHeight,
            int minimumY
    ) {
        PlanetTerrainRouter router = router(settings);
        return PlanetCaveSampler.isCave(settings, router, lunarSurface, x, y, z, surfaceHeight, minimumY);
    }

    public static boolean floodsCaves(PlanetGenerationSettings settings) {
        return router(settings).floodsCaves();
    }

    /** Vanilla-like solid bottom with a deterministic, ragged four-block skirt. */
    public static boolean isBedrock(
            PlanetGenerationSettings settings,
            int x,
            int y,
            int z,
            int minimumY
    ) {
        if (!generatesTerrain(settings)) {
            return false;
        }
        int depth = y - minimumY;
        if (depth < 0 || depth > 4) {
            return false;
        }
        if (depth == 0) {
            return true;
        }
        double chance = (5.0D - depth) / 5.0D;
        return PlanetNoise.unit(settings.seed() ^ 0x4C8D17B2A960E35FL, x, y, z) < chance;
    }
}
