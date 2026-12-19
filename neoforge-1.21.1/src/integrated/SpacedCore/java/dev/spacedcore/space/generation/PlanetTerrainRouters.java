package dev.spacedcore.space.generation;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** Registry containing the built-in planet terrain routers. */
public final class PlanetTerrainRouters {
    private static final Map<ResourceLocation, PlanetTerrainRouter> ROUTERS = new LinkedHashMap<>();

    public static final PlanetTerrainRouter ROCKY = register(new RockyRouter());
    public static final PlanetTerrainRouter MARS = register(new MarsRouter());
    public static final PlanetTerrainRouter FLAT = register(new FlatRouter());
    public static final PlanetTerrainRouter MOUNTAINOUS = register(new MountainousRouter());
    public static final PlanetTerrainRouter VOLCANIC = register(new VolcanicRouter());
    public static final PlanetTerrainRouter OCEANIC = register(new OceanicRouter());
    public static final PlanetTerrainRouter ICY = register(new IcyRouter());
    public static final PlanetTerrainRouter CRATERED = register(new CrateredRouter());
    public static final PlanetTerrainRouter METALLIC = register(new MetallicRouter());
    public static final PlanetTerrainRouter TOXIC = register(new ToxicRouter());
    public static final PlanetTerrainRouter GAS_GIANT = register(new GasGiantRouter());

    private PlanetTerrainRouters() {
    }

    public static PlanetTerrainRouter get(ResourceLocation id) {
        return ROUTERS.getOrDefault(id, ROCKY);
    }

    public static Map<ResourceLocation, PlanetTerrainRouter> definitions() {
        return Map.copyOf(ROUTERS);
    }

    private static PlanetTerrainRouter register(PlanetTerrainRouter router) {
        ROUTERS.put(router.id(), router);
        return router;
    }

    private abstract static class BaseRouter implements PlanetTerrainRouter {
        private final ResourceLocation id;
        private final double caveMultiplier;
        private final PlanetCaveStyle caveStyle;
        private final boolean generatesTerrain;
        private final boolean floodsCaves;

        BaseRouter(
                PlanetTypeDefinition type,
                double caveMultiplier,
                PlanetCaveStyle caveStyle,
                boolean generatesTerrain,
                boolean floodsCaves
        ) {
            this.id = type.id();
            this.caveMultiplier = caveMultiplier;
            this.caveStyle = caveStyle;
            this.generatesTerrain = generatesTerrain;
            this.floodsCaves = floodsCaves;
        }

        @Override
        public final ResourceLocation id() {
            return this.id;
        }

        @Override
        public final double caveMultiplier() {
            return this.caveMultiplier;
        }

        @Override
        public final PlanetCaveStyle caveStyle() {
            return this.caveStyle;
        }

        @Override
        public final boolean generatesTerrain() {
            return this.generatesTerrain;
        }

        @Override
        public final boolean floodsCaves() {
            return this.floodsCaves;
        }
    }

    private static final class RockyRouter extends BaseRouter {
        RockyRouter() {
            super(PlanetTypes.ROCKY, 1.0D, PlanetCaveStyle.ROCKY, true, false);
        }

        @Override
        public double sampleHeight(PlanetGenerationSettings profile, int x, int z) {
            Context c = new Context(profile, PlanetTypes.ROCKY);
            return c.base()
                    + c.fractal(0L, x, z, c.scale(), 4) * c.amplitude()
                    + c.fractal(0x57A40B9D3E18C2A1L, x, z, c.scale() * 0.30D, 3)
                    * c.amplitude() * (1.0D - c.erosion()) * 0.38D
                    + c.crater(x, z, 0.55D)
                    + c.volcano(x, z, 0.55D);
        }
    }

    /** Earth-like rocky terrain with stronger relief, carved channels, and rare shield volcanoes. */
    private static final class MarsRouter extends BaseRouter {
        private static final long MOUNTAIN_FIELD = 0x4B17D2A6E90C358FL;
        private static final double MOUNTAIN_CELL_SIZE = 16_384.0D;

        MarsRouter() {
            super(PlanetTypes.MARS, 1.0D, PlanetCaveStyle.MARS_CHEESE, true, false);
        }

        @Override
        public double sampleHeight(PlanetGenerationSettings profile, int x, int z) {
            Context c = new Context(profile, PlanetTypes.MARS);
            MarsBiomeSource.TerrainBlend biomeBlend = MarsBiomeSource.terrainBlendAt(profile.seed(), x, z);
            double province = c.fractal(0x2B0E8C51D7A4396FL, x, z, c.scale() * 9.0D, 3);
            double ruggedness = smooth(clamp01((province + 0.22D) / 0.78D));

            // Warp the smaller terrain fields so ridges and valleys do not read as regular bands.
            double warpX = c.fractal(0x7C3196E25A04B8DFL, x, z, c.scale() * 3.7D, 3) * c.scale() * 1.15D;
            double warpZ = c.fractal(0x51E84A0D2F73C6B9L, x, z, c.scale() * 3.7D, 3) * c.scale() * 1.15D;
            int warpedX = x + (int) Math.round(warpX);
            int warpedZ = z + (int) Math.round(warpZ);

            double broadRelief = c.fractal(0x1B62E48C05D9A73FL, warpedX, warpedZ, c.scale() * 2.5D, 4);
            double roughRelief = c.fractal(0x72A9C031F5E84D6BL, warpedX, warpedZ, c.scale() * 0.58D, 4);
            double localRelief = c.amplitude() * ruggedness;
            double mountainRidges = c.ridge(0x3E17B6A9D2C8504FL, warpedX, warpedZ, c.scale() * 1.55D, 4);
            double mountains = Math.pow(Math.max(0.0D, (mountainRidges - 0.78D) / 0.22D), 2.0D)
                    * localRelief * 0.72D;

            // Canyons are concentrated in rough uplands instead of cutting every region alike.
            double canyonField = c.ridge(0x6A9D03E2B74C158FL, warpedX, warpedZ, c.scale() * 0.82D, 3);
            double canyonDepth = Math.pow(Math.max(0.0D, (canyonField - 0.90D) / 0.10D), 1.35D)
                    * localRelief * 0.95D;

            double marsHeight = c.base()
                    + province * c.amplitude() * 0.20D
                    + broadRelief * c.amplitude() * (0.22D + ruggedness * 0.42D)
                    + roughRelief * c.amplitude() * (0.08D + ruggedness * 0.38D)
                    + mountains
                    - canyonDepth
                    + shieldMountain(profile.seed(), x, z, c.amplitude());

            double specialBiomeHeight = marsHeight;
            if (biomeBlend.region() == MarsBiomeSource.Region.GREAT_LAND) {
                // The anomalous grassland is comparatively calm so its tall,
                // leafless oak trunks read clearly against the red planet.
                specialBiomeHeight = c.base()
                        + province * c.amplitude() * 0.10D
                        + broadRelief * c.amplitude() * 0.20D
                        + roughRelief * c.amplitude() * 0.08D;
            } else if (biomeBlend.region() == MarsBiomeSource.Region.FROZEN_LAND) {
                double shelves = c.fractal(0x36C19A7E4D20B58FL, warpedX, warpedZ, c.scale() * 2.1D, 4);
                specialBiomeHeight = c.base()
                        + province * c.amplitude() * 0.08D
                        + shelves * c.amplitude() * 0.28D
                        + roughRelief * c.amplitude() * 0.18D
                        + frozenNeedlePeaks(profile.seed(), x, z, c.amplitude());
            }

            return marsHeight + (specialBiomeHeight - marsHeight) * biomeBlend.weight();
        }

        /** Rare steep peaks with pointed tops; the profile has no flat summit plateau. */
        private static double frozenNeedlePeaks(long seed, int x, int z, double amplitude) {
            final int cellSize = 620;
            int cellX = fastFloor(x / (double) cellSize);
            int cellZ = fastFloor(z / (double) cellSize);
            double result = 0.0D;
            for (int offsetX = -1; offsetX <= 1; offsetX++) {
                for (int offsetZ = -1; offsetZ <= 1; offsetZ++) {
                    int candidateX = cellX + offsetX;
                    int candidateZ = cellZ + offsetZ;
                    long hash = hash(seed ^ 0x0E7A_3C91_B452_D68FL, candidateX, candidateZ);
                    if (unit(mix64(hash + 1L)) > 0.42D) {
                        continue;
                    }
                    double centerX = (candidateX + unit(hash)) * cellSize;
                    double centerZ = (candidateZ + unit(mix64(hash))) * cellSize;
                    double radius = 128.0D + unit(mix64(hash + 2L)) * 120.0D;
                    double height = 82.0D + unit(mix64(hash + 3L)) * 72.0D;
                    double distance = Math.hypot(x - centerX, z - centerZ) / radius;
                    double edgeNoise = fractal2D(hash ^ 0x91D4_5A2C_6E08_B37FL,
                            x, z, radius * 0.58D, 0.62D, 3);
                    distance *= 1.0D + edgeNoise * 0.10D;
                    if (distance < 1.0D) {
                        result = Math.max(result, height * Math.pow(1.0D - distance, 1.38D));
                    }
                }
            }
            return result;
        }

        private static double shieldMountain(long seed, int x, int z, double amplitude) {
            int cellX = fastFloor(x / MOUNTAIN_CELL_SIZE);
            int cellZ = fastFloor(z / MOUNTAIN_CELL_SIZE);
            double result = 0.0D;
            for (int offsetX = -1; offsetX <= 1; offsetX++) {
                for (int offsetZ = -1; offsetZ <= 1; offsetZ++) {
                    int candidateX = cellX + offsetX;
                    int candidateZ = cellZ + offsetZ;
                    long hash = hash(seed ^ MOUNTAIN_FIELD, candidateX, candidateZ);
                    if (unit(mix64(hash + 3L)) > 0.30D) {
                        continue;
                    }
                    double centerX = (candidateX + 0.18D + unit(hash) * 0.64D) * MOUNTAIN_CELL_SIZE;
                    double centerZ = (candidateZ + 0.18D + unit(mix64(hash)) * 0.64D) * MOUNTAIN_CELL_SIZE;
                    double radius = 245.0D + unit(mix64(hash + 1L)) * 205.0D;
                    double height = Math.min(178.0D, amplitude * (1.55D + unit(mix64(hash + 2L)) * 1.25D));
                    double distance = Math.hypot(x - centerX, z - centerZ) / radius;
                    double edgeVariation = fractal2D(hash ^ 0x36C9A71B5E2048D3L, x, z, radius * 0.72D, 0.55D, 3);
                    distance *= 1.0D + edgeVariation * 0.12D;
                    if (distance < 1.0D) {
                        // Broad radial slopes evoke a shield volcano rather than a sharp cone.
                        double slope = 1.0D - smooth(distance);
                        result = Math.max(result, height * Math.pow(slope, 1.12D));
                    }
                }
            }
            return result;
        }
    }

    private static final class FlatRouter extends BaseRouter {
        FlatRouter() {
            super(PlanetTypes.FLAT, 1.35D, PlanetCaveStyle.NOODLE, true, false);
        }

        @Override
        public double sampleHeight(PlanetGenerationSettings profile, int x, int z) {
            Context c = new Context(profile, PlanetTypes.FLAT);
            double broad = c.fractal(0x13A5B7C9D2468E01L, x, z, c.scale() * 2.4D, 3);
            double detail = c.fractal(0x45F91A2B7C3D08E6L, x, z, c.scale() * 0.45D, 2);
            return c.base() + broad * c.amplitude() * 0.34D + detail * c.amplitude() * 0.10D;
        }
    }

    private static final class MountainousRouter extends BaseRouter {
        MountainousRouter() {
            super(PlanetTypes.MOUNTAINOUS, 1.25D, PlanetCaveStyle.LARGE, true, false);
        }

        @Override
        public double sampleHeight(PlanetGenerationSettings profile, int x, int z) {
            Context c = new Context(profile, PlanetTypes.MOUNTAINOUS);
            double ridge = c.ridge(0x6E7F103A9C2D45B8L, x, z, c.scale() * 0.72D, 5);
            double foothills = c.fractal(0x28D03B57F9A14C6EL, x, z, c.scale() * 1.55D, 3);
            return c.base() + (ridge * ridge * 1.75D - 0.48D) * c.amplitude()
                    + foothills * c.amplitude() * 0.35D + c.crater(x, z, 0.20D);
        }
    }

    private static final class VolcanicRouter extends BaseRouter {
        VolcanicRouter() {
            super(PlanetTypes.VOLCANIC, 1.55D, PlanetCaveStyle.VOLCANIC_CHEESE, true, false);
        }

        @Override
        public double sampleHeight(PlanetGenerationSettings profile, int x, int z) {
            Context c = new Context(profile, PlanetTypes.VOLCANIC);
            double brokenGround = c.fractal(0x74C30EA52B8961DFL, x, z, c.scale() * 0.72D, 4);
            return c.base() + brokenGround * c.amplitude() * 0.62D
                    + c.volcano(x, z, 2.8D) + c.crater(x, z, 0.18D);
        }
    }

    private static final class OceanicRouter extends BaseRouter {
        OceanicRouter() {
            super(PlanetTypes.OCEANIC, 0.70D, PlanetCaveStyle.OCEANIC, true, true);
        }

        @Override
        public double sampleHeight(PlanetGenerationSettings profile, int x, int z) {
            Context c = new Context(profile, PlanetTypes.OCEANIC);
            double continents = c.fractal(0x2D89A470C6F13B5EL, x, z, c.scale() * 2.0D, 4);
            double islands = Math.max(0.0D, c.ridge(0x19F6C2D84A7B305EL, x, z, c.scale() * 0.62D, 3) - 0.52D);
            return c.base() - c.amplitude() * 0.42D
                    + continents * c.amplitude() * 0.90D
                    + islands * c.amplitude() * 2.15D;
        }
    }

    private static final class IcyRouter extends BaseRouter {
        IcyRouter() {
            super(PlanetTypes.ICY, 1.0D, PlanetCaveStyle.LAYERED_ICY, true, false);
        }

        @Override
        public double sampleHeight(PlanetGenerationSettings profile, int x, int z) {
            Context c = new Context(profile, PlanetTypes.ICY);
            double shelf = c.fractal(0x7B192D43E5A60CF8L, x, z, c.scale() * 2.2D, 3);
            double fractures = c.ridge(0x32E56A809BC17D4FL, x, z, c.scale() * 0.38D, 3);
            return c.base() + shelf * c.amplitude() * 0.72D
                    + Math.max(0.0D, fractures - 0.72D) * c.amplitude() * 0.55D;
        }
    }

    private static final class CrateredRouter extends BaseRouter {
        CrateredRouter() {
            super(PlanetTypes.CRATERED, 1.35D, PlanetCaveStyle.CRATERED_CHEESE, true, false);
        }

        @Override
        public double sampleHeight(PlanetGenerationSettings profile, int x, int z) {
            Context c = new Context(profile, PlanetTypes.CRATERED);
            if (profile.parameter(PlanetGenerationSettings.LUNAR_SURFACE, 0.0D) <= 0.5D) {
                return c.base()
                        + c.fractal(0x51E8C294A70D3B6FL, x, z, c.scale() * 1.45D, 3) * c.amplitude() * 0.42D
                        + c.crater(x, z, 1.65D);
            }
            // The Moon needs broad elevation changes plus several smaller noise
            // bands so its surface reads as broken, windless regolith instead of
            // a flat plane with a few isolated craters.
            double broad = c.fractal(0x51E8C294A70D3B6FL, x, z, c.scale() * 1.35D, 4);
            double rugged = c.fractal(0x2A73F19C5E40B86DL, x, z, c.scale() * 0.42D, 3);
            double broken = c.fractal(0x6D90C2B4E17A583FL, x, z, c.scale() * 0.15D, 2);
            double spines = c.ridge(0x1F4B8D3A6C9072E5L, x, z, c.scale() * 0.29D, 4);
            double sharpSpines = Math.pow(Math.max(0.0D, spines - 0.58D) * 2.38D, 1.35D);
            boolean farSide = MoonBiomeSource.isBackSide(profile.seed(), x, z);
            boolean scorchedWastes = MoonBiomeSource.isScorchedWastes(profile.seed(), x, z);
            // The far side is deliberately much more broken than the near side:
            // ridged noise produces narrow high points instead of rounded hills.
            double irregularity = farSide ? 1.55D : 1.0D;
            double farSideCraters = farSide || scorchedWastes
                    ? farSideCraterField(profile.seed(), x, z, c.amplitude())
                    : 0.0D;
            double nestedCraters = farSide
                    ? nestedCraterField(profile.seed(), x, z, c.amplitude())
                    : 0.0D;
            double terrainHeight = c.base()
                    + broad * c.amplitude() * 0.52D * irregularity
                    + rugged * c.amplitude() * 0.34D * irregularity
                    + broken * c.amplitude() * 0.14D * irregularity
                    + sharpSpines * c.amplitude() * 0.92D * (farSide ? 1.0D : 0.0D)
                    + c.crater(x, z, 1.45D)
                    + farSideCraters
                    + nestedCraters;
            return terrainHeight;
        }
    }

    private static final class MetallicRouter extends BaseRouter {
        MetallicRouter() {
            super(PlanetTypes.METALLIC, 1.0D, PlanetCaveStyle.METALLIC, true, false);
        }

        @Override
        public double sampleHeight(PlanetGenerationSettings profile, int x, int z) {
            Context c = new Context(profile, PlanetTypes.METALLIC);
            double raw = c.fractal(0x3AC8E5610D7B24F9L, x, z, c.scale() * 0.78D, 5) * c.amplitude();
            double terraces = Math.rint(raw / 4.0D) * 4.0D;
            double seams = c.ridge(0x63D1F90A4E27B85CL, x, z, c.scale() * 0.24D, 2);
            return c.base() + terraces + (seams - 0.5D) * c.amplitude() * 0.20D + c.crater(x, z, 0.45D);
        }
    }

    private static final class ToxicRouter extends BaseRouter {
        ToxicRouter() {
            super(PlanetTypes.TOXIC, 1.20D, PlanetCaveStyle.TOXIC, true, false);
        }

        @Override
        public double sampleHeight(PlanetGenerationSettings profile, int x, int z) {
            Context c = new Context(profile, PlanetTypes.TOXIC);
            double mesas = c.fractal(0x0C49B2E875A31D6FL, x, z, c.scale() * 0.92D, 4);
            double channels = c.ridge(0x5E18C3A9702D4B6FL, x, z, c.scale() * 0.30D, 3);
            return c.base() + mesas * c.amplitude() * 0.78D
                    - Math.max(0.0D, channels - 0.64D) * c.amplitude() * 1.10D
                    + c.volcano(x, z, 0.42D);
        }
    }

    private static final class GasGiantRouter extends BaseRouter {
        GasGiantRouter() {
            super(PlanetTypes.GAS_GIANT, 0.0D, PlanetCaveStyle.VOID, false, false);
        }

        @Override
        public double sampleHeight(PlanetGenerationSettings profile, int x, int z) {
            Context c = new Context(profile, PlanetTypes.GAS_GIANT);
            double bands = Math.sin((z + (profile.seed() & 1023L)) / Math.max(18.0D, c.scale() * 0.32D));
            double storms = c.fractal(0x79D20B4E61C835AFL, x, z, c.scale() * 1.8D, 4);
            return c.base() + bands * c.amplitude() * 0.36D + storms * c.amplitude() * 0.58D;
        }
    }

    /** Shared profile-aware noise context used by every router. */
    private record Context(PlanetGenerationSettings profile, PlanetTypeDefinition type) {
        double base() {
            return this.profile.parameter(PlanetGenerationSettings.BASE_HEIGHT, this.type.baseHeight());
        }

        double amplitude() {
            double scale = Math.max(0.05D, this.profile.parameter(PlanetGenerationSettings.TERRAIN_SCALE, 1.0D));
            double gravity = Math.max(0.08D, this.profile.parameter(PlanetGenerationSettings.GRAVITY, 1.0D));
            double gravityShape = clamp(1.0D / Math.sqrt(gravity), 0.62D, 1.55D);
            return this.type.terrainAmplitude() * scale * gravityShape;
        }

        double roughness() {
            return clamp01(this.profile.parameter(PlanetGenerationSettings.ROUGHNESS, this.type.roughness()));
        }

        double erosion() {
            double atmosphere = clamp01(this.profile.parameter(PlanetGenerationSettings.ATMOSPHERE, 0.0D));
            return clamp01(this.profile.parameter(PlanetGenerationSettings.EROSION, this.type.erosion()) + atmosphere * 0.08D);
        }

        double scale() {
            return Math.max(24.0D, this.type.horizontalScale() * (0.80D + this.erosion() * 0.70D));
        }

        double fractal(long salt, int x, int z, double scale, int octaves) {
            return fractal2D(this.profile.seed() ^ salt, x, z, Math.max(8.0D, scale), this.roughness(), octaves);
        }

        double ridge(long salt, int x, int z, double scale, int octaves) {
            return 1.0D - Math.abs(this.fractal(salt, x, z, scale, octaves));
        }

        double crater(int x, int z, double strength) {
            // Static bodies can deliberately exceed the normal 0..1 profile
            // range. Values above one pack crater cells closer together, which
            // gives the Moon its heavily bombarded appearance.
            double frequency = clamp(this.profile.parameter(
                    PlanetGenerationSettings.CRATER_FREQUENCY,
                    this.type.craterFrequency()
            ), 0.0D, 2.0D);
            return craterShape(this.profile.seed(), x, z, frequency, this.amplitude()) * strength;
        }

        double volcano(int x, int z, double strength) {
            double volcanism = clamp01(this.profile.parameter(PlanetGenerationSettings.VOLCANISM, this.type.volcanism()));
            if (volcanism <= 0.001D) {
                return 0.0D;
            }
            double field = Math.max(0.0D, valueNoise2D(
                    this.profile.seed() ^ 0x2406BA5E8D31C7F9L,
                    x / 84.0D,
                    z / 84.0D
            ));
            return Math.pow(field, 5.0D) * this.amplitude() * volcanism * strength;
        }
    }

    private static double craterShape(long seed, int x, int z, double frequency, double amplitude) {
        if (frequency <= 0.001D) {
            return 0.0D;
        }
        double cellSize = craterCellSize(frequency);
        int cellX = fastFloor(x / cellSize);
        int cellZ = fastFloor(z / cellSize);
        double result = 0.0D;
        for (int offsetX = -1; offsetX <= 1; offsetX++) {
            for (int offsetZ = -1; offsetZ <= 1; offsetZ++) {
                int candidateX = cellX + offsetX;
                int candidateZ = cellZ + offsetZ;
                long hash = hash(seed ^ 0x782AC941D90563BEL, candidateX, candidateZ);
                double centerX = (candidateX + unit(hash)) * cellSize;
                double centerZ = (candidateZ + unit(mix64(hash))) * cellSize;
                double radius = cellSize * (0.12D + unit(mix64(hash + 1L)) * 0.20D);
                double normalizedDistance = Math.hypot(x - centerX, z - centerZ) / radius;
                if (normalizedDistance < 1.0D) {
                    double bowl = -Math.pow(1.0D - normalizedDistance, 2.0D) * amplitude * (0.35D + frequency);
                    double rim = Math.exp(-Math.pow((normalizedDistance - 0.86D) / 0.11D, 2.0D))
                            * amplitude * (0.10D + frequency * 0.18D);
                    result = Math.min(result, bowl) + rim;
                }
            }
        }
        return result;
    }

    private static double craterCellSize(double frequency) {
        double cellSize = 190.0D - Math.min(1.0D, frequency) * 125.0D;
        if (frequency > 1.0D) {
            cellSize -= (frequency - 1.0D) * 20.0D;
        }
        return Math.max(48.0D, cellSize);
    }

    /** Adds occasional crater-within-crater impacts to ordinary far-side craters. */
    private static double nestedCraterField(long seed, int x, int z, double amplitude) {
        double cellSize = craterCellSize(1.35D);
        int cellX = fastFloor(x / cellSize);
        int cellZ = fastFloor(z / cellSize);
        double result = 0.0D;
        for (int offsetX = -1; offsetX <= 1; offsetX++) {
            for (int offsetZ = -1; offsetZ <= 1; offsetZ++) {
                int candidateX = cellX + offsetX;
                int candidateZ = cellZ + offsetZ;
                long hash = hash(seed ^ 0x782AC941D90563BEL, candidateX, candidateZ);
                // Only some parent craters have a secondary impact.
                if (unit(mix64(hash + 4L)) > 0.34D) {
                    continue;
                }
                double centerX = (candidateX + unit(hash)) * cellSize;
                double centerZ = (candidateZ + unit(mix64(hash))) * cellSize;
                double parentRadius = cellSize * (0.12D + unit(mix64(hash + 1L)) * 0.20D);
                double parentDistance = Math.hypot(x - centerX, z - centerZ) / parentRadius;
                if (parentDistance > 0.96D) {
                    continue;
                }

                double angle = unit(mix64(hash + 5L)) * Math.PI * 2.0D;
                double offset = unit(mix64(hash + 6L)) * parentRadius * 0.52D;
                double nestedX = centerX + Math.cos(angle) * offset;
                double nestedZ = centerZ + Math.sin(angle) * offset;
                double nestedRadius = parentRadius * (0.18D + unit(mix64(hash + 7L)) * 0.18D);
                double distance = Math.hypot(x - nestedX, z - nestedZ) / nestedRadius;
                if (distance < 1.0D) {
                    result -= Math.pow(1.0D - distance, 1.85D) * amplitude * 0.82D;
                    result += Math.exp(-Math.pow((distance - 0.86D) / 0.10D, 2.0D))
                            * amplitude * 0.28D;
                }
            }
        }
        return result;
    }

    /**
     * Far-side impact field. Most cells contain a 64-ish block crater; a lower
     * probability produces 128-192 block basins that visibly alter the horizon.
     */
    private static double farSideCraterField(long seed, int x, int z, double amplitude) {
        double cellSize = 1_024.0D;
        int cellX = fastFloor(x / cellSize);
        int cellZ = fastFloor(z / cellSize);
        double result = 0.0D;
        for (int offsetX = -1; offsetX <= 1; offsetX++) {
            for (int offsetZ = -1; offsetZ <= 1; offsetZ++) {
                int candidateX = cellX + offsetX;
                int candidateZ = cellZ + offsetZ;
                long hash = hash(seed ^ 0x3B6F18D2A4C957E0L, candidateX, candidateZ);
                double centerX = (candidateX + unit(hash)) * cellSize;
                double centerZ = (candidateZ + unit(mix64(hash))) * cellSize;
                boolean extreme = unit(mix64(hash + 1L)) < 0.18D;
                double radius = extreme
                        ? 64.0D + unit(mix64(hash + 2L)) * 32.0D
                        : 32.0D + unit(mix64(hash + 3L)) * 8.0D;
                double distance = Math.hypot(x - centerX, z - centerZ) / radius;
                if (distance > 1.24D) {
                    continue;
                }

                double depth = amplitude * (extreme ? 4.6D : 2.35D);
                if (distance < 1.0D) {
                    result -= Math.pow(1.0D - distance, 1.65D) * depth;
                    result += Math.exp(-Math.pow((distance - 0.91D) / 0.075D, 2.0D))
                            * amplitude * (extreme ? 1.45D : 0.95D);
                    result += nestedFarSideCraters(
                            seed ^ 0x6A52E8C19D34B70FL,
                            hash,
                            x,
                            z,
                            centerX,
                            centerZ,
                            radius,
                            amplitude
                    );
                } else {
                    // A raised, irregular rim keeps giant basins readable from a
                    // distance instead of leaving a perfectly circular hole.
                    result += Math.exp(-Math.pow((distance - 1.08D) / 0.12D, 2.0D))
                            * amplitude * (extreme ? 0.70D : 0.48D);
                }
            }
        }
        return result;
    }

    /** Places a couple of small impacts inside each large far-side basin. */
    private static double nestedFarSideCraters(
            long seed,
            long parentHash,
            int x,
            int z,
            double parentX,
            double parentZ,
            double parentRadius,
            double amplitude
    ) {
        double result = 0.0D;
        for (int index = 0; index < 2; index++) {
            long hash = mix64(seed ^ parentHash ^ (long) index * 0x9E3779B97F4A7C15L);
            double angle = unit(hash) * Math.PI * 2.0D;
            double offset = unit(mix64(hash + 1L)) * parentRadius * 0.48D;
            double centerX = parentX + Math.cos(angle) * offset;
            double centerZ = parentZ + Math.sin(angle) * offset;
            double radius = parentRadius * (0.10D + unit(mix64(hash + 2L)) * 0.10D);
            double distance = Math.hypot(x - centerX, z - centerZ) / radius;
            if (distance < 1.0D) {
                result -= Math.pow(1.0D - distance, 2.0D) * amplitude * 0.85D;
                result += Math.exp(-Math.pow((distance - 0.88D) / 0.10D, 2.0D)) * amplitude * 0.30D;
            }
        }
        return result;
    }

    private static double fractal2D(long seed, int x, int z, double scale, double roughness, int octaves) {
        double total = 0.0D;
        double amplitude = 1.0D;
        double amplitudeSum = 0.0D;
        double frequency = 1.0D;
        double persistence = 0.32D + roughness * 0.46D;
        for (int octave = 0; octave < octaves; octave++) {
            total += valueNoise2D(
                    seed + octave * 0x9E3779B97F4A7C15L,
                    x / scale * frequency,
                    z / scale * frequency
            ) * amplitude;
            amplitudeSum += amplitude;
            amplitude *= persistence;
            frequency *= 2.0D;
        }
        return amplitudeSum == 0.0D ? 0.0D : total / amplitudeSum;
    }

    private static double valueNoise2D(long seed, double x, double z) {
        int x0 = fastFloor(x);
        int z0 = fastFloor(z);
        double tx = smooth(x - x0);
        double tz = smooth(z - z0);
        double n00 = signed(hash(seed, x0, z0));
        double n10 = signed(hash(seed, x0 + 1, z0));
        double n01 = signed(hash(seed, x0, z0 + 1));
        double n11 = signed(hash(seed, x0 + 1, z0 + 1));
        return lerp(lerp(n00, n10, tx), lerp(n01, n11, tx), tz);
    }

    private static long hash(long seed, int x, int z) {
        return mix64(seed ^ (long) x * 0x632BE59BD9B4E019L ^ (long) z * 0x9E3779B97F4A7C15L);
    }

    private static long mix64(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    private static double signed(long hash) {
        return unit(hash) * 2.0D - 1.0D;
    }

    private static double unit(long hash) {
        return (hash >>> 11) * 0x1.0p-53;
    }

    private static double smooth(double value) {
        return value * value * (3.0D - 2.0D * value);
    }

    private static double lerp(double from, double to, double delta) {
        return from + (to - from) * delta;
    }

    private static int fastFloor(double value) {
        int integer = (int) value;
        return value < integer ? integer - 1 : integer;
    }

    private static double clamp01(double value) {
        return clamp(value, 0.0D, 1.0D);
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
