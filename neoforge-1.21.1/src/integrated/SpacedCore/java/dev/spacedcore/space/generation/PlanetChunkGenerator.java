package dev.spacedcore.space.generation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.worldgen.OreVeinGenerator;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;

/**
 * Generates one dedicated dynamic planet dimension from its immutable PlanetData profile.
 * The Moon opts into its own Moon Rock, Moon Sand, and far-side ancient rock palette.
 */
public final class PlanetChunkGenerator extends ChunkGenerator {
    public static final MapCodec<PlanetChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(generator -> generator.biomeSource),
            net.minecraft.resources.ResourceLocation.CODEC.fieldOf("environment")
                    .xmap(
                            id -> dev.spacedcore.space.PlanetEnvironment.byId(id.getPath()),
                            environment -> net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("orionstech", environment.id())
                    )
                    .forGetter(generator -> generator.environment),
            PlanetGenerationSettings.CODEC
                    .optionalFieldOf("profile", PlanetGenerationSettings.LEGACY_CODEC_FALLBACK)
                    .forGetter(generator -> generator.profile),
            Codec.unboundedMap(Codec.STRING, Codec.intRange(0, 10_000))
                    .optionalFieldOf("ore_vein_shares", Map.of())
                    .forGetter(generator -> generator.oreVeinShares),
            Codec.BOOL.optionalFieldOf("lunar_surface", false)
                    .forGetter(generator -> generator.lunarSurface),
            Codec.BOOL.optionalFieldOf("mars_surface", false)
                    .forGetter(generator -> generator.marsSurface)
    ).apply(instance, PlanetChunkGenerator::new));

    private final dev.spacedcore.space.PlanetEnvironment environment;
    private final PlanetGenerationSettings profile;
    private final Map<String, Integer> oreVeinShares;
    private final boolean lunarSurface;
    private final boolean marsSurface;
    private long terrainSeed;

    public PlanetChunkGenerator(
            BiomeSource biomeSource,
            dev.spacedcore.space.PlanetEnvironment environment,
            PlanetGenerationSettings profile
    ) {
        this(biomeSource, environment, profile, Map.of(), false);
    }

    public PlanetChunkGenerator(
            BiomeSource biomeSource,
            dev.spacedcore.space.PlanetEnvironment environment,
            PlanetGenerationSettings profile,
            Map<String, Integer> oreVeinShares
    ) {
        this(biomeSource, environment, profile, oreVeinShares, false);
    }

    public PlanetChunkGenerator(
            BiomeSource biomeSource,
            dev.spacedcore.space.PlanetEnvironment environment,
            PlanetGenerationSettings profile,
            Map<String, Integer> oreVeinShares,
            boolean lunarSurface
    ) {
        this(biomeSource, environment, profile, oreVeinShares, lunarSurface, false);
    }

    public PlanetChunkGenerator(
            BiomeSource biomeSource,
            dev.spacedcore.space.PlanetEnvironment environment,
            PlanetGenerationSettings profile,
            Map<String, Integer> oreVeinShares,
            boolean lunarSurface,
            boolean marsSurface
    ) {
        super(biomeSource, biome -> marsSurface ? biome.value().getGenerationSettings() : BiomeGenerationSettings.EMPTY);
        this.environment = environment == null ? dev.spacedcore.space.PlanetEnvironment.OVERWORLD : environment;
        this.profile = profile == null
                ? PlanetGenerationSettings.legacy("dynamic_fallback", 1_000, 15, 0)
                : profile;
        this.oreVeinShares = Map.copyOf(oreVeinShares == null ? Map.of() : oreVeinShares);
        this.lunarSurface = lunarSurface;
        this.marsSurface = marsSurface;
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public ChunkGeneratorStructureState createState(
            HolderLookup<StructureSet> structureSetLookup,
            RandomState randomState,
            long seed
    ) {
        this.terrainSeed = seed;
        return ChunkGeneratorStructureState.createForFlat(randomState, seed, this.biomeSource, Stream.empty());
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(
            Blender blender,
            RandomState randomState,
            StructureManager structureManager,
            ChunkAccess chunk
    ) {
        if (!PlanetTerrainSampler.generatesTerrain(this.profile)) {
            return CompletableFuture.completedFuture(chunk);
        }
        BlockState bedrock = Blocks.BEDROCK.defaultBlockState();
        BlockState water = Blocks.WATER.defaultBlockState();
        BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();
        Heightmap oceanFloor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        Heightmap worldSurface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        int chunkMinX = chunk.getPos().getMinBlockX();
        int chunkMinZ = chunk.getPos().getMinBlockZ();
        int minimumY = Math.max(this.getMinY(), chunk.getMinBuildHeight());
        int maximumY = Math.min(this.getMinY() + this.getGenDepth() - 1, chunk.getMaxBuildHeight() - 1);

        for (int localX = 0; localX < 16; localX++) {
            int worldX = chunkMinX + localX;
            for (int localZ = 0; localZ < 16; localZ++) {
                int worldZ = chunkMinZ + localZ;
                int terrainHeight = Math.min(maximumY, PlanetTerrainSampler.terrainHeight(this.profile, worldX, worldZ));
                int seaLevel = Math.min(maximumY, PlanetTerrainSampler.seaLevel(this.profile));
                for (int y = minimumY; y <= terrainHeight; y++) {
                    BlockState state;
                    if (PlanetTerrainSampler.isBedrock(this.profile, worldX, y, worldZ, minimumY)) {
                        state = bedrock;
                    } else if (PlanetTerrainSampler.isCave(
                            this.profile,
                            this.lunarSurface,
                            worldX,
                            y,
                            worldZ,
                            terrainHeight,
                            minimumY
                    )) {
                        if (PlanetTerrainSampler.floodsCaves(this.profile) && y <= seaLevel) {
                            chunk.setBlockState(position.set(localX, y, localZ), water, false);
                            worldSurface.update(localX, y, localZ, water);
                        }
                        continue;
                    } else {
                        state = this.terrainState(worldX, y, worldZ, terrainHeight);
                    }
                    chunk.setBlockState(position.set(localX, y, localZ), state, false);
                    oceanFloor.update(localX, y, localZ, state);
                    worldSurface.update(localX, y, localZ, state);
                }
                for (int y = Math.max(minimumY, terrainHeight + 1); y <= seaLevel; y++) {
                    chunk.setBlockState(position.set(localX, y, localZ), water, false);
                    worldSurface.update(localX, y, localZ, water);
                }
            }
        }
        OreVeinGenerator.generatePlanetChunk(
                chunk,
                this.profile,
                this.oreVeinShares,
                minimumY,
                maximumY
        );
        if (this.lunarSurface) {
            MoonImpactSites.carve(chunk, this.terrainSeed, this.profile);
        }
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        if (!PlanetTerrainSampler.generatesTerrain(this.profile)) {
            return level.getMinBuildHeight();
        }
        int terrainHeight = PlanetTerrainSampler.terrainHeight(this.profile, x, z);
        boolean worldSurface = type == Heightmap.Types.WORLD_SURFACE || type == Heightmap.Types.WORLD_SURFACE_WG
                || type == Heightmap.Types.MOTION_BLOCKING || type == Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
        int top = worldSurface ? Math.max(terrainHeight, PlanetTerrainSampler.seaLevel(this.profile)) : terrainHeight;
        return Math.max(level.getMinBuildHeight(), Math.min(level.getMaxBuildHeight(), top + 1));
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        int terrainHeight = PlanetTerrainSampler.terrainHeight(this.profile, x, z);
        int seaLevel = PlanetTerrainSampler.seaLevel(this.profile);
        BlockState[] states = new BlockState[level.getHeight()];
        Arrays.fill(states, Blocks.AIR.defaultBlockState());
        if (!PlanetTerrainSampler.generatesTerrain(this.profile)) {
            return new NoiseColumn(level.getMinBuildHeight(), states);
        }
        BlockState bedrock = Blocks.BEDROCK.defaultBlockState();
        for (int index = 0; index < states.length; index++) {
            int y = level.getMinBuildHeight() + index;
            if (y <= terrainHeight) {
                if (PlanetTerrainSampler.isBedrock(this.profile, x, y, z, level.getMinBuildHeight())) {
                    states[index] = bedrock;
                } else if (!PlanetTerrainSampler.isCave(
                        this.profile,
                        this.lunarSurface,
                        x,
                        y,
                        z,
                        terrainHeight,
                        level.getMinBuildHeight()
                )) {
                    states[index] = this.terrainState(x, y, z, terrainHeight);
                } else if (PlanetTerrainSampler.floodsCaves(this.profile) && y <= seaLevel) {
                    states[index] = Blocks.WATER.defaultBlockState();
                }
            } else if (y <= seaLevel) {
                states[index] = Blocks.WATER.defaultBlockState();
            }
        }
        return new NoiseColumn(level.getMinBuildHeight(), states);
    }

    @Override
    public void applyCarvers(
            WorldGenRegion level,
            long seed,
            RandomState random,
            BiomeManager biomeManager,
            StructureManager structureManager,
            ChunkAccess chunk,
            GenerationStep.Carving step
    ) {
    }

    @Override
    public void buildSurface(WorldGenRegion level, StructureManager structureManager, RandomState random, ChunkAccess chunk) {
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager) {
        super.applyBiomeDecoration(level, chunk, structureManager);
        if (this.marsSurface) {
            this.decorateMarsBiomes(level, chunk);
        }
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion level) {
    }

    @Override
    public int getGenDepth() {
        return this.environment == dev.spacedcore.space.PlanetEnvironment.OVERWORLD ? 384 : 256;
    }

    @Override
    public int getSeaLevel() {
        return PlanetTerrainSampler.generatesTerrain(this.profile)
                ? PlanetTerrainSampler.seaLevel(this.profile)
                : this.getMinY();
    }

    @Override
    public int getMinY() {
        return this.environment == dev.spacedcore.space.PlanetEnvironment.OVERWORLD ? -64 : 0;
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState random, BlockPos pos) {
        info.add("SpacedCore planet type: " + this.profile.type());
        info.add("SpacedCore terrain router: " + PlanetTerrainSampler.router(this.profile).id());
        info.add("SpacedCore ore profile: " + this.profile.oreProfile());
    }

    private BlockState terrainState(int x, int y, int z, int terrainHeight) {
        if (this.marsSurface) {
            MarsBiomeSource.Region region = this.marsBiomeRegionAt(x, z);
            if (region == MarsBiomeSource.Region.GREAT_LAND) {
                if (y == terrainHeight) {
                    return NFContent.MARS_GRASS.get().defaultBlockState();
                }
                if (y > terrainHeight - 5) {
                    return NFContent.MARS_DIRT.get().defaultBlockState();
                }
                return NFContent.MARS_ROCK.get().defaultBlockState();
            }
            if (region == MarsBiomeSource.Region.FROZEN_LAND) {
                if (y == terrainHeight) {
                    return Blocks.ICE.defaultBlockState();
                }
                if (y > terrainHeight - 18) {
                    return Blocks.PACKED_ICE.defaultBlockState();
                }
                return NFContent.MARS_ROCK.get().defaultBlockState();
            }
            return y > terrainHeight - 3
                    ? NFContent.MARS_RED_SAND.get().defaultBlockState()
                    : NFContent.MARS_ROCK.get().defaultBlockState();
        }
        if (!this.lunarSurface) {
            return NFContent.PLANETARY_REGOLITH.get().defaultBlockState();
        }
        if (MoonBiomeSource.isBackSide(this.profile.seed(), x, z)) {
            int ancientDepth = ancientMoonRockDepth(x, z);
            if (y > terrainHeight - ancientDepth) {
                return NFContent.ANCIENT_MOON_ROCK.get().defaultBlockState();
            }
            return NFContent.MOON_ROCK.get().defaultBlockState();
        }
        int moonSandDepth = moonSandDepth(x, z);
        if (y > terrainHeight - moonSandDepth) {
            return NFContent.MOON_SAND.get().defaultBlockState();
        }
        return NFContent.MOON_ROCK.get().defaultBlockState();
    }

    private MarsBiomeSource.Region marsBiomeRegionAt(int x, int z) {
        long biomeSeed = this.biomeSource instanceof MarsBiomeSource marsBiomeSource
                ? marsBiomeSource.biomeNoiseSeed()
                : this.profile.seed();
        return MarsBiomeSource.regionAt(biomeSeed, x, z);
    }

    /** Adds the deliberately bare Great Land trees and Frozen Land ice formations. */
    private void decorateMarsBiomes(WorldGenLevel level, ChunkAccess chunk) {
        ChunkPos chunkPos = chunk.getPos();
        RandomSource random = RandomSource.create(this.profile.seed()
                ^ chunkPos.toLong() * 0x9E3779B97F4A7C15L ^ 0x4D4152535F464541L);
        int minX = chunkPos.getMinBlockX();
        int minZ = chunkPos.getMinBlockZ();

        if (random.nextFloat() < 0.48F) {
            for (int attempt = 0; attempt < 8; attempt++) {
                int x = minX + 2 + random.nextInt(12);
                int z = minZ + 2 + random.nextInt(12);
                if (this.marsBiomeRegionAt(x, z) != MarsBiomeSource.Region.GREAT_LAND) {
                    continue;
                }
                int surfaceY = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
                int treeHeight = 42 + random.nextInt(43);
                if (surfaceY <= level.getMinBuildHeight()
                        || surfaceY + treeHeight >= level.getMaxBuildHeight()
                        || !level.getBlockState(new BlockPos(x, surfaceY, z)).isAir()) {
                    continue;
                }
                BlockState trunk = Blocks.OAK_LOG.defaultBlockState()
                        .setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
                for (int offset = 0; offset < treeHeight; offset++) {
                    level.setBlock(new BlockPos(x, surfaceY + offset, z), trunk, 2);
                }
                break;
            }
        }

        if (random.nextFloat() < 0.72F) {
            int x = minX + 4 + random.nextInt(8);
            int z = minZ + 4 + random.nextInt(8);
            if (this.marsBiomeRegionAt(x, z) == MarsBiomeSource.Region.FROZEN_LAND) {
                this.placeBlueIceMass(level, x, z, random);
            }
        }

        if (random.nextFloat() < 0.72F) {
            this.placeFrozenStalactite(level, chunkPos, random);
        }
    }

    private void placeBlueIceMass(WorldGenLevel level, int centerX, int centerZ, RandomSource random) {
        int surfaceY = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, centerX, centerZ);
        int radius = 2 + random.nextInt(3);
        double verticalRadius = 1.4D + random.nextDouble() * 1.2D;
        double centerY = surfaceY + 0.5D;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -1; dy <= (int) Math.ceil(verticalRadius); dy++) {
                    double distance = dx * dx / (double) (radius * radius)
                            + dz * dz / (double) (radius * radius)
                            + Math.pow((dy - 0.35D) / verticalRadius, 2.0D);
                    if (distance > 1.0D) {
                        continue;
                    }
                    int x = centerX + dx;
                    int z = centerZ + dz;
                    int y = (int) Math.floor(centerY + dy);
                    if (this.marsBiomeRegionAt(x, z) != MarsBiomeSource.Region.FROZEN_LAND) {
                        continue;
                    }
                    BlockPos position = new BlockPos(x, y, z);
                    BlockState existing = level.getBlockState(position);
                    if (existing.isAir() || existing.is(Blocks.ICE) || existing.is(Blocks.PACKED_ICE)
                            || existing.is(Blocks.SNOW_BLOCK) || existing.is(NFContent.MARS_ROCK.get())) {
                        level.setBlock(position, Blocks.BLUE_ICE.defaultBlockState(), 2);
                    }
                }
            }
        }
    }

    /** Grows a tapered ice spike downward from an exposed cave ceiling. */
    private void placeFrozenStalactite(WorldGenLevel level, ChunkPos chunkPos, RandomSource random) {
        for (int attempt = 0; attempt < 5; attempt++) {
            int x = chunkPos.getMinBlockX() + random.nextInt(16);
            int z = chunkPos.getMinBlockZ() + random.nextInt(16);
            if (this.marsBiomeRegionAt(x, z) != MarsBiomeSource.Region.FROZEN_LAND) {
                continue;
            }
            int surfaceY = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
            int startY = surfaceY - 8 - random.nextInt(64);
            int minimumY = level.getMinBuildHeight() + 8;
            int scanEnd = Math.max(minimumY, startY - 24);
            for (int y = startY; y >= scanEnd; y--) {
                BlockPos ceiling = new BlockPos(x, y + 1, z);
                BlockPos tip = new BlockPos(x, y, z);
                if (!level.getBlockState(ceiling).isFaceSturdy(level, ceiling, Direction.DOWN)
                        || !level.getBlockState(tip).isAir()) {
                    continue;
                }
                int length = 4 + random.nextInt(8);
                for (int offset = 0; offset < length; offset++) {
                    BlockPos position = new BlockPos(x, y - offset, z);
                    if (!level.getBlockState(position).isAir()) {
                        break;
                    }
                    level.setBlock(position, Blocks.PACKED_ICE.defaultBlockState(), 2);
                }
                return;
            }
        }
    }

    /** Surface-rule equivalent for the far side: five or six layers of old rock. */
    private int ancientMoonRockDepth(int x, int z) {
        double broad = PlanetNoise.value2D(this.profile.seed() ^ 0x4E7A19C2D6B305F1L, x / 38.0D, z / 38.0D);
        double detail = PlanetNoise.value2D(this.profile.seed() ^ 0x8B23D5F06A914C7EL, x / 13.0D, z / 13.0D);
        return broad * 0.72D + detail * 0.28D > 0.05D ? 6 : 5;
    }

    /** Creates occasional broad, stable Moon Sand patches with continuous, organic boundaries. */
    private int moonSandDepth(int x, int z) {
        // Interpolated value noise avoids the old 6x6 lattice's visible rectangular
        // edges while keeping the result deterministic for a given planet seed.
        double broad = moonPatchNoise(x, z, 32, 0x9E3779B97F4A7C15L);
        double detail = moonPatchNoise(x, z, 12, 0xC2B2AE3D27D4EB4FL);
        double field = broad * 0.72D + detail * 0.28D;
        // The threshold leaves roughly one eighth of the surface as broad sand
        // patches; the second threshold creates occasional two-block deposits.
        if (field < 0.76D) {
            return 0;
        }
        return field > 0.88D ? 2 : 1;
    }

    private double moonPatchNoise(int x, int z, int cellSize, long salt) {
        long cellX = Math.floorDiv((long) x, cellSize);
        long cellZ = Math.floorDiv((long) z, cellSize);
        double localX = (double) Math.floorMod((long) x, cellSize) / cellSize;
        double localZ = (double) Math.floorMod((long) z, cellSize) / cellSize;
        double smoothX = localX * localX * (3.0D - 2.0D * localX);
        double smoothZ = localZ * localZ * (3.0D - 2.0D * localZ);
        double northWest = moonPatchRandom(cellX, cellZ, salt);
        double northEast = moonPatchRandom(cellX + 1L, cellZ, salt);
        double southWest = moonPatchRandom(cellX, cellZ + 1L, salt);
        double southEast = moonPatchRandom(cellX + 1L, cellZ + 1L, salt);
        double north = lerp(northWest, northEast, smoothX);
        double south = lerp(southWest, southEast, smoothX);
        return lerp(north, south, smoothZ);
    }

    private double moonPatchRandom(long cellX, long cellZ, long salt) {
        long hash = mix64(this.profile.seed() ^ salt ^ cellX * 0x9E3779B97F4A7C15L ^ cellZ * 0xC2B2AE3D27D4EB4FL);
        return (double) (hash >>> 11) * 0x1.0p-53;
    }

    private static double lerp(double first, double second, double amount) {
        return first + (second - first) * amount;
    }

    private static long mix64(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }
}
