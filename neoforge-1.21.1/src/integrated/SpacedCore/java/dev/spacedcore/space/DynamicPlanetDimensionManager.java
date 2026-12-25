package dev.spacedcore.space;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.spacedcore.SpacedCore;
import dev.spacedcore.space.generation.PlanetChunkGenerator;
import dev.spacedcore.space.generation.PlanetGenerationSettings;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LoggerChunkProgressListener;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.border.BorderChangeListener;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * Creates one real ServerLevel per explored, unnamed planet. Named celestial
 * bodies such as the Moon are defined by static dimension JSON and are only
 * attached here for saves whose baked dimension registry predates that data.
 * On restart only dimensions containing a saved player are reconstructed;
 * loading every explored planet makes vanilla drain every planet's
 * chunk-unload queue during shutdown.
 */
public final class DynamicPlanetDimensionManager {
    private static final String DIMENSION_FOLDER = "planet";
    private static final ResourceKey<Level> MOON_DIMENSION = ResourceKey.create(
            Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "moon")
    );
    private static final ResourceKey<Level> MARS_DIMENSION = ResourceKey.create(
            Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "mars")
    );
    private static final ResourceKey<Level> SPACE_TRAVEL_DIMENSION = ResourceKey.create(
            Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "space_travel")
    );
    private static final ResourceKey<DimensionType> SPACE_TRAVEL_DIMENSION_TYPE = ResourceKey.create(
            Registries.DIMENSION_TYPE,
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "space_travel")
    );
    private static final PlanetGenerationSettings SPACE_TRAVEL_PROFILE = new PlanetGenerationSettings(
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "gas_giant"),
            3_844_674_407_370_955_161L,
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "balanced"),
            Map.of()
    );

    private DynamicPlanetDimensionManager() {
    }

    public static ResourceLocation dimensionId(PlanetData planet) {
        return planetDimensionId(planet.name());
    }

    public static ResourceKey<Level> dimensionKey(PlanetData planet) {
        return ResourceKey.create(Registries.DIMENSION, dimensionId(planet));
    }

    /** Runtime dimension key used by command-created Solar System destinations. */
    public static ResourceKey<Level> solarPlanetDimensionKey(String planetName) {
        if (planetName != null && "mars".equalsIgnoreCase(planetName)) {
            return MARS_DIMENSION;
        }
        return ResourceKey.create(Registries.DIMENSION, planetDimensionId(planetName));
    }

    /** Accepts the old runtime Mars key when reading existing rocket linkers/routes. */
    public static boolean isSolarPlanetDimension(String planetName, ResourceKey<Level> dimension) {
        if (dimension == null) {
            return false;
        }
        if (solarPlanetDimensionKey(planetName).equals(dimension)) {
            return true;
        }
        return planetName != null
                && "mars".equalsIgnoreCase(planetName)
                && dimension.location().equals(planetDimensionId("mars"));
    }

    public static ResourceKey<Level> moonDimensionKey() {
        return MOON_DIMENSION;
    }

    public static ResourceKey<Level> marsDimensionKey() {
        return MARS_DIMENSION;
    }

    public static ResourceKey<Level> spaceTravelDimensionKey() {
        return SPACE_TRAVEL_DIMENSION;
    }

    /** Returns the cached level or creates the planet's persistent dimension now. */
    public static ServerLevel ensureLevel(MinecraftServer server, PlanetData planet) {
        if (server == null || planet == null) {
            return null;
        }
        return ensureConfiguredLevel(
                server,
                dimensionKey(planet),
                planet.environment(),
                planet.generationSettings(),
                planet.oreVeinProfile().placementShares(),
                "dynamic planet"
        );
    }

    /**
     * Creates a runtime dimension for a fixed Solar System planet. The level is
     * intentionally lazy and is not added to the saved celestial catalog.
     */
    public static ServerLevel ensureSolarPlanetLevel(MinecraftServer server, PlanetSnapshot snapshot) {
        if (server == null || snapshot == null || snapshot.name().isBlank()) {
            return null;
        }
        if ("mars".equalsIgnoreCase(snapshot.name())) {
            return ensureStaticPlanetLevel(server, MARS_DIMENSION, "mars");
        }
        ResourceLocation type = ResourceLocation.tryParse(snapshot.planetType());
        if (type == null) {
            type = ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "rocky");
        }
        ResourceLocation oreProfile = ResourceLocation.tryParse(snapshot.oreProfile());
        if (oreProfile == null) {
            oreProfile = ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "balanced");
        }
        PlanetGenerationSettings profile = new PlanetGenerationSettings(
                type,
                snapshot.name().hashCode(),
                oreProfile,
                Map.of(
                        PlanetGenerationSettings.GRAVITY, snapshot.gravityMilliG() / 1_000.0D,
                        PlanetGenerationSettings.TEMPERATURE, (double) snapshot.temperatureCelsius(),
                        PlanetGenerationSettings.ATMOSPHERE, snapshot.oxygenPermille() / 1_000.0D
                )
        );
        Map<String, Integer> minerals = Map.of(
                "iron", snapshot.iron(),
                "gold", snapshot.gold(),
                "titanium", snapshot.titanium(),
                "lithium", snapshot.lithium()
        );
        PlanetData planet = new PlanetData(
                snapshot.name(),
                snapshot.environment(),
                snapshot.gravityMilliG(),
                snapshot.temperatureCelsius(),
                snapshot.oxygenPermille(),
                minerals,
                snapshot.parentStar(),
                snapshot.radiusEarths(),
                snapshot.orbitalDistanceAu(),
                snapshot.orbitalSpeedKmPerSecond(),
                snapshot.orbitalPhaseRadians(),
                snapshot.mapColor(),
                profile
        );
        return ensureLevel(server, planet);
    }

    private static ServerLevel ensureStaticPlanetLevel(MinecraftServer server, ResourceKey<Level> key, String path) {
        if (server == null || !server.isSameThread() || server.overworld() == null) {
            return null;
        }
        ServerLevel existing = server.getLevel(key);
        if (existing != null) {
            return existing;
        }
        synchronized (server) {
            existing = server.getLevel(key);
            if (existing != null) {
                return existing;
            }
            ResourceLocation resourceId = ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "dimension/" + path + ".json");
            LevelStem stem = server.getResourceManager().getResource(resourceId)
                    .map(resource -> {
                        try (var reader = resource.openAsReader()) {
                            return LevelStem.CODEC.parse(
                                            RegistryOps.create(JsonOps.INSTANCE, server.registryAccess()),
                                            JsonParser.parseReader(reader)
                                    )
                                    .resultOrPartial(error -> SpacedCore.LOGGER.error(
                                            "Could not decode static {} dimension {}: {}", path, resourceId, error
                                    ))
                                    .orElse(null);
                        } catch (Exception exception) {
                            SpacedCore.LOGGER.error("Could not read static {} dimension {}", path, resourceId, exception);
                            return null;
                        }
                    })
                    .orElse(null);
            if (stem == null) {
                SpacedCore.LOGGER.error("Static {} dimension resource {} was not found or could not be decoded", path, resourceId);
                return null;
            }
            try {
                ServerLevel created = createLevel(server, key, stem);
                @SuppressWarnings("deprecation")
                Map<ResourceKey<Level>, ServerLevel> levels = server.forgeGetWorldMap();
                levels.put(key, created);
                markWorldsDirty(server);
                NeoForge.EVENT_BUS.post(new LevelEvent.Load(created));
                SpacedCore.LOGGER.info("Loaded static {} dimension {}", path, key.location());
                return created;
            } catch (RuntimeException exception) {
                SpacedCore.LOGGER.error("Could not load static {} dimension {}", path, key.location(), exception);
                return null;
            }
        }
    }

    /**
     * Loads the Moon from {@code data/spaced_core/dimension/moon.json}.
     *
     * <p>Vanilla bakes all dimensions in the selected world preset when a new
     * world is created. Existing worlds (and the GameTest server) can have a
     * baked registry that predates this file, so the static stem is decoded
     * from the server resource manager here and attached as a normal
     * {@link ServerLevel}. The generator and dimension type still come from
     * the static data file; no Moon profile is constructed in Java.</p>
     */
    public static ServerLevel ensureMoonLevel(MinecraftServer server) {
        if (server == null) {
            return null;
        }
        ServerLevel existing = server.getLevel(MOON_DIMENSION);
        if (existing != null) {
            return existing;
        }
        if (!server.isSameThread() || server.overworld() == null) {
            return null;
        }

        synchronized (server) {
            existing = server.getLevel(MOON_DIMENSION);
            if (existing != null) {
                return existing;
            }
            LevelStem stem = loadStaticMoonStem(server);
            if (stem == null) {
                return null;
            }
            try {
                ServerLevel created = createLevel(server, MOON_DIMENSION, stem);
                @SuppressWarnings("deprecation")
                Map<ResourceKey<Level>, ServerLevel> levels = server.forgeGetWorldMap();
                levels.put(MOON_DIMENSION, created);
                markWorldsDirty(server);
                NeoForge.EVENT_BUS.post(new LevelEvent.Load(created));
                SpacedCore.LOGGER.info("Loaded static Moon dimension {}", MOON_DIMENSION.location());
                return created;
            } catch (RuntimeException exception) {
                SpacedCore.LOGGER.error("Could not load static Moon dimension {}", MOON_DIMENSION.location(), exception);
                return null;
            }
        }
    }

    /** Creates the empty interplanetary travel level used while a rocket is in transit. */
    public static ServerLevel ensureSpaceTravelLevel(MinecraftServer server) {
        return ensureConfiguredLevel(
                server,
                SPACE_TRAVEL_DIMENSION,
                PlanetEnvironment.OVERWORLD,
                SPACE_TRAVEL_PROFILE,
                Map.of(),
                "space travel",
                SPACE_TRAVEL_DIMENSION_TYPE
        );
    }

    static ServerLevel ensureOrbitLevel(MinecraftServer server, ResourceKey<Level> key) {
        return ensureConfiguredLevel(server, key, PlanetEnvironment.OVERWORLD, SPACE_TRAVEL_PROFILE, Map.of(),
                "orbit", ResourceKey.create(Registries.DIMENSION_TYPE, OrbitDimensions.EFFECTS));
    }

    private static ServerLevel ensureConfiguredLevel(
            MinecraftServer server,
            ResourceKey<Level> key,
            PlanetEnvironment environment,
            PlanetGenerationSettings profile,
            Map<String, Integer> oreVeinShares,
            String description
    ) {
        return ensureConfiguredLevel(
                server,
                key,
                environment,
                profile,
                oreVeinShares,
                description,
                dimensionTypeKey(environment)
        );
    }

    private static ServerLevel ensureConfiguredLevel(
            MinecraftServer server,
            ResourceKey<Level> key,
            PlanetEnvironment environment,
            PlanetGenerationSettings profile,
            Map<String, Integer> oreVeinShares,
            String description,
            ResourceKey<DimensionType> dimensionTypeKey
    ) {
        if (server == null || key == null || environment == null || profile == null) {
            return null;
        }
        ServerLevel existing = server.getLevel(key);
        if (existing != null) {
            return existing;
        }
        if (!server.isSameThread()) {
            SpacedCore.LOGGER.error("Refusing to create planet dimension {} outside the server thread", key.location());
            return null;
        }

        synchronized (server) {
            existing = server.getLevel(key);
            if (existing != null) {
                return existing;
            }
            try {
                ServerLevel created = createDynamicLevel(server, key, environment, profile, oreVeinShares, dimensionTypeKey);
                @SuppressWarnings("deprecation")
                Map<ResourceKey<Level>, ServerLevel> levels = server.forgeGetWorldMap();
                levels.put(key, created);
                markWorldsDirty(server);
                NeoForge.EVENT_BUS.post(new LevelEvent.Load(created));
                if (OrbitDimensions.isOrbit(key)) {
                    SpacedCore.LOGGER.info("Opened orbit dimension {}", key.location());
                } else {
                    SpacedCore.LOGGER.info("Created {} dimension {} with router {} and seed {}",
                            description, key.location(), profile.type(), profile.seed());
                }
                return created;
            } catch (RuntimeException exception) {
                SpacedCore.LOGGER.error("Could not create {} dimension {}", description, key.location(), exception);
                return null;
            }
        }
    }

    /**
     * Rebuilds explored dimensions referenced by saved player data.
     *
     * <p>Normal planet travel remains lazy through {@link #ensureLevel}. Restoring
     * this small subset before player login preserves logout positions without
     * keeping every planet ServerLevel alive for the whole server session.</p>
     */
    public static void restorePlayerOccupiedLevels(MinecraftServer server, SpaceSavedData space) {
        if (server == null || space == null) {
            return;
        }
        Set<ResourceLocation> requiredDimensions = readSavedPlayerDimensions(server);
        if (requiredDimensions.isEmpty()) {
            return;
        }
        int restored = 0;
        for (ResourceLocation id : requiredDimensions) {
            ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, id);
            // Mars is attached by vanilla after the overworld load event.
            if (isSolarPlanetDimension("mars", key)) continue;
            if ((OrbitDimensions.isOrbit(key) || id.getPath().startsWith(DIMENSION_FOLDER + "/"))
                    && OrbitDimensions.ensure(server, key) != null) {
                restored++;
            }
        }
        if (restored > 0) {
            SpacedCore.LOGGER.info("Restored {} player-occupied dynamic planet dimension(s)", restored);
        }
    }

    private static Set<ResourceLocation> readSavedPlayerDimensions(MinecraftServer server) {
        Set<ResourceLocation> dimensions = new HashSet<>();
        CompoundTag host = server.getWorldData().getLoadedPlayerTag();
        if (host != null) {
            ResourceLocation id = ResourceLocation.tryParse(host.getString("Dimension"));
            if (id != null && SpacedCore.MOD_ID.equals(id.getNamespace())) dimensions.add(id);
        }
        Path playerDataDirectory = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        if (!Files.isDirectory(playerDataDirectory)) {
            return dimensions;
        }

        try (DirectoryStream<Path> files = Files.newDirectoryStream(playerDataDirectory, "*.dat")) {
            for (Path file : files) {
                try {
                    CompoundTag player = NbtIo.readCompressed(file, NbtAccounter.create(16L * 1024L * 1024L));
                    ResourceLocation dimension = ResourceLocation.tryParse(player.getString("Dimension"));
                    if (dimension != null && SpacedCore.MOD_ID.equals(dimension.getNamespace())) {
                        dimensions.add(dimension);
                    }
                } catch (IOException | RuntimeException exception) {
                    SpacedCore.LOGGER.warn("Could not inspect saved player dimension in {}", file, exception);
                }
            }
        } catch (IOException exception) {
            SpacedCore.LOGGER.warn("Could not inspect player data directory {}", playerDataDirectory, exception);
        }
        return dimensions;
    }

    private static ServerLevel createDynamicLevel(
            MinecraftServer server,
            ResourceKey<Level> key,
            PlanetEnvironment environment,
            PlanetGenerationSettings profile,
            Map<String, Integer> oreVeinShares,
            ResourceKey<DimensionType> dimensionTypeKey
    ) {
        Holder<DimensionType> dimensionType = server.registryAccess()
                .registryOrThrow(Registries.DIMENSION_TYPE)
                .getHolderOrThrow(dimensionTypeKey);
        if (OrbitDimensions.isOrbit(key)) {
            var voidBiome = server.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.THE_VOID);
            var empty = new FlatLevelGeneratorSettings(Optional.of(HolderSet.direct()), voidBiome, List.of());
            empty.updateLayers();
            return createLevel(server, key, new LevelStem(dimensionType, new FlatLevelSource(empty)));
        }
        Holder<Biome> biome = server.registryAccess()
                .lookupOrThrow(Registries.BIOME)
                .getOrThrow(biomeKey(environment));
        LevelStem stem = new LevelStem(
                dimensionType,
                new PlanetChunkGenerator(
                        new FixedBiomeSource(biome),
                        environment,
                        profile,
                        oreVeinShares,
                        false
                )
        );
        return createLevel(server, key, stem);
    }

    private static ServerLevel createLevel(MinecraftServer server, ResourceKey<Level> key, LevelStem stem) {
        LevelStorageSource.LevelStorageAccess storage = ObfuscationReflectionHelper.getPrivateValue(
                MinecraftServer.class,
                server,
                "storageSource"
        );
        if (storage == null) {
            throw new IllegalStateException("MinecraftServer storageSource was unavailable");
        }

        DerivedLevelData levelData = new DerivedLevelData(
                server.getWorldData(),
                server.getWorldData().overworldData()
        );
        long biomeZoomSeed = BiomeManager.obfuscateSeed(server.getWorldData().worldGenOptions().seed());
        ServerLevel level = new ServerLevel(
                server,
                // ServerLevel's chunk sorter asks this executor for processors and
                // synchronously waits for the answers. Passing MinecraftServer here
                // deadlocks when a dimension is created from a server-tick handler,
                // because the server ends up waiting for work queued back to itself.
                // Vanilla uses MinecraftServer.executor, which is Util.backgroundExecutor().
                Util.backgroundExecutor(),
                storage,
                levelData,
                key,
                stem,
                LoggerChunkProgressListener.createCompleted(),
                server.getWorldData().isDebugWorld(),
                biomeZoomSeed,
                List.of(),
                false,
                server.overworld().getRandomSequences()
        );
        level.getWorldBorder().applySettings(server.overworld().getWorldBorder().createSettings());
        server.overworld().getWorldBorder().addListener(
                new BorderChangeListener.DelegateBorderChangeListener(level.getWorldBorder())
        );
        return level;
    }

    private static LevelStem loadStaticMoonStem(MinecraftServer server) {
        ResourceLocation resourceId = ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "dimension/moon.json");
        try {
            return server.getResourceManager().getResource(resourceId)
                    .map(resource -> {
                        try (var reader = resource.openAsReader()) {
                            JsonElement json = JsonParser.parseReader(reader);
                            return LevelStem.CODEC.parse(
                                            RegistryOps.create(JsonOps.INSTANCE, server.registryAccess()),
                                            json
                                    )
                                    .resultOrPartial(error -> SpacedCore.LOGGER.error(
                                            "Could not decode static Moon dimension {}: {}", resourceId, error
                                    ))
                                    .orElse(null);
                        } catch (Exception exception) {
                            SpacedCore.LOGGER.error("Could not read static Moon dimension {}", resourceId, exception);
                            return null;
                        }
                    })
                    .orElseGet(() -> {
                        SpacedCore.LOGGER.error("Static Moon dimension resource {} was not found", resourceId);
                        return null;
                    });
        } catch (RuntimeException exception) {
            SpacedCore.LOGGER.error("Could not access static Moon dimension {}", resourceId, exception);
            return null;
        }
    }

    private static ResourceKey<DimensionType> dimensionTypeKey(PlanetEnvironment environment) {
        return switch (environment) {
            case NETHER -> BuiltinDimensionTypes.NETHER;
            case END -> BuiltinDimensionTypes.END;
            default -> BuiltinDimensionTypes.OVERWORLD;
        };
    }

    private static ResourceKey<Biome> biomeKey(PlanetEnvironment environment) {
        return switch (environment) {
            case NETHER -> Biomes.NETHER_WASTES;
            case END -> Biomes.END_HIGHLANDS;
            default -> Biomes.PLAINS;
        };
    }

    private static ResourceLocation planetDimensionId(String planetName) {
        String safeName = (planetName == null ? "unknown" : planetName)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9._-]", "_");
        return ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, DIMENSION_FOLDER + "/" + safeName);
    }

    @SuppressWarnings("deprecation")
    private static void markWorldsDirty(MinecraftServer server) {
        server.markWorldsDirty();
    }
}
