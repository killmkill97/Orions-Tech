package dev.spacedcore.space;

import dev.spacedcore.registry.NFContent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Materializes the shared catalog as real entities in the void travel world. */
public final class SpaceTravelCelestialManager {
    /** The physical scale used by the travel map: one AU is one hundred blocks. */
    public static final double AU_TO_BLOCKS = 100.0D;
    public static final double KILOMETERS_PER_AU = 149_597_870.7D;
    public static final double KILOMETERS_PER_BLOCK = KILOMETERS_PER_AU / AU_TO_BLOCKS;
    public static final double LIGHT_YEAR_TO_BLOCKS = AU_TO_BLOCKS * 63_241.077084D;
    public static final double EARTH_RADIUS_KILOMETERS = 6_371.0D;
    public static final double TRAVEL_PLANE_Y = 480.0D;
    /** Very distant systems remain fixed; only nearby orbits consume updates. */
    private static final double ORBIT_UPDATE_DISTANCE_BLOCKS = 2_000_000.0D;
    /** Bodies are rehydrated and kept loaded only while a traveller can reach them. */
    private static final double BODY_REHYDRATION_DISTANCE_BLOCKS = 4_096.0D;
    /** Minecraft's section-coordinate range is finite; keep entities inside it. */
    private static final double MAX_WORLD_RADIUS_BLOCKS = 29_000_000.0D;
    private static final String SOLAR_STAR_ID = "sol/star";
    /** Orbital reference only. The travel sky already draws the Sun. */
    private static final Vec3 SOLAR_ORIGIN = new Vec3(0.5D, TRAVEL_PLANE_Y, 128.5D);

    private SpaceTravelCelestialManager() {
    }

    public static void tick(ServerLevel level) {
        if (level.dimension() != DynamicPlanetDimensionManager.spaceTravelDimensionKey()
                || level.getGameTime() % 20L != 0L) {
            return;
        }

        if (level.players().isEmpty()) return;
        SpaceSavedData savedData = SpaceSavedData.get(level);
        List<BodySpec> bodies = catalogBodies(savedData);

        Map<String, Vec3> positions = new HashMap<>();
        Map<String, Boolean> activeBodies = new HashMap<>();
        for (BodySpec spec : bodies) {
            Vec3 position = safeWorldPosition(positionOf(spec, positions, level.getGameTime() / 20.0D));
            positions.put(spec.id(), position);
            // Travel sky positions are observer-relative. Physical map entities would duplicate them.
            if (renderedInSky(spec.id())) continue;
            boolean active = isNearTraveller(level, position);
            activeBodies.put(spec.id(), active);
            if (active) {
                // Keep the entity section alive while a player is using the
                // travel map. This also re-loads a body saved in a chunk that
                // was unloaded by an older build.
                ChunkPos chunk = new ChunkPos(BlockPos.containing(position));
                level.setChunkForced(chunk.x, chunk.z, true);
            }
        }

        Map<String, CelestialBodyEntity> loaded = new LinkedHashMap<>();
        for (Entity entity : level.getAllEntities()) {
            if (entity instanceof CelestialBodyEntity body && !body.bodyId().isBlank()) {
                if (renderedInSky(body.bodyId())) {
                    body.discard();
                    continue;
                }
                CelestialBodyEntity previous = loaded.putIfAbsent(body.bodyId(), body);
                // A one-time recovery can overlap an entity that was still in
                // the process of loading from an old, unforced chunk. Keep a
                // single copy for each stable catalog ID.
                if (previous != null && previous != body) {
                    body.discard();
                }
            }
        }

        for (BodySpec spec : bodies) {
            Vec3 position = positions.get(spec.id());
            CelestialBodyEntity entity = loaded.get(spec.id());
            // The materialized set is only a historical migration marker. An
            // active body may have been removed by an older version or lost
            // while its chunk was unloading, so rebuild it when a traveller
            // can observe it. Distant bodies are deferred until approached.
            if (entity == null && activeBodies.getOrDefault(spec.id(), false)) {
                entity = NFContent.CELESTIAL_BODY.get().create(level);
                if (entity != null) {
                    entity.initialize(spec.id(), spec.name(), spec.radiusBlocks(), spec.color(), spec.star());
                    entity.moveTo(position.x, position.y, position.z, 0.0F, 0.0F);
                    entity.setNoGravity(true);
                    if (level.addFreshEntity(entity)) {
                        savedData.markCelestialBodyMaterialized(spec.id());
                    }
                }
            }
            if (entity != null && shouldUpdateOrbit(spec, position)) {
                entity.setPos(safeWorldPosition(position));
            }
        }
    }

    /** Returns the exact world-space position used for a catalog body. */
    public static Vec3 positionFor(ServerLevel level, String bodyId) {
        SpaceSavedData savedData = SpaceSavedData.get(level);
        Map<String, Vec3> positions = new HashMap<>();
        double elapsed = level.getGameTime() / 20.0D;
        for (BodySpec spec : catalogBodies(savedData)) {
            Vec3 position = positionOf(spec, positions, elapsed);
            positions.put(spec.id(), position);
            if (spec.id().equals(bodyId)) {
                return position;
            }
        }
        return null;
    }

    private static boolean shouldUpdateOrbit(BodySpec spec, Vec3 position) {
        return spec.star() || position.distanceToSqr(SOLAR_ORIGIN) <= ORBIT_UPDATE_DISTANCE_BLOCKS * ORBIT_UPDATE_DISTANCE_BLOCKS;
    }

    static boolean renderedInSky(String id) {
        return SOLAR_STAR_ID.equals(id) || id.startsWith("sol/moon/")
                || id.startsWith("sol/planet/") && PlanetModel.named(id.substring("sol/planet/".length())) != PlanetModel.OTHER;
    }

    private static boolean isNearTraveller(ServerLevel level, Vec3 position) {
        double rangeSqr = BODY_REHYDRATION_DISTANCE_BLOCKS * BODY_REHYDRATION_DISTANCE_BLOCKS;
        return level.players().stream().anyMatch(player -> player.distanceToSqr(position) <= rangeSqr);
    }

    private static Vec3 positionOf(BodySpec spec, Map<String, Vec3> positions, double elapsedSeconds) {
        if (spec.star()) {
            return spec.anchor();
        }
        Vec3 parent = positions.getOrDefault(spec.parentId(), spec.anchor());
        if (spec.orbitalDistanceAu() <= 0.0D) {
            return parent;
        }
        double angle = spec.phaseRadians();
        // Do not spend a tick integrating an orbit whose physical position is
        // already far beyond the active travel neighborhood (the Oort-cloud
        // bodies are intentionally static until a future long-range route is
        // implemented).
        if (parent.distanceToSqr(SOLAR_ORIGIN) <= ORBIT_UPDATE_DISTANCE_BLOCKS * ORBIT_UPDATE_DISTANCE_BLOCKS
                && spec.orbitalDistanceAu() * AU_TO_BLOCKS <= ORBIT_UPDATE_DISTANCE_BLOCKS) {
            double angularVelocity = spec.orbitalSpeedKmPerSecond()
                    / (spec.orbitalDistanceAu() * KILOMETERS_PER_AU);
            angle += elapsedSeconds * angularVelocity;
        }
        double radius = spec.orbitalDistanceAu() * AU_TO_BLOCKS;
        return parent.add(Math.cos(angle) * radius, 0.0D, Math.sin(angle) * radius);
    }

    private static List<BodySpec> catalogBodies(SpaceSavedData savedData) {
        List<BodySpec> result = new ArrayList<>();
        List<StarSystemSnapshot> systems = new ArrayList<>(SpaceCatalogSnapshot.from(savedData).systems());
        java.util.Set<String> discoveredFixedIds = systems.stream()
                .map(StarSystemSnapshot::fixedCatalogId)
                .filter(id -> id != null && !id.isBlank())
                .collect(java.util.stream.Collectors.toSet());
        // The fixed registry is part of the catalog even before a player has
        // pressed Discover in the observatory. Materialize those entries too,
        // while reusing any generated system already present in saved data.
        for (FixedCelestialCatalog.Definition definition : FixedCelestialCatalog.definitions()) {
            if (discoveredFixedIds.contains(definition.id())) {
                continue;
            }
            FixedCelestialCatalog.SkyPosition mapPosition = FixedCelestialCatalog.projectedPosition(definition);
            systems.add(StarSystemSnapshot.from(
                    -2,
                    FixedCelestialCatalog.createSystem(definition, mapPosition.x(), mapPosition.y())
            ));
        }
        for (StarSystemSnapshot system : systems) {
            String systemId = system.solar()
                    ? "sol"
                    : "system/" + idPart(system.fixedCatalogId().isBlank() ? system.name() : system.fixedCatalogId());
            Vec3 starPosition = system.solar()
                    ? SOLAR_ORIGIN
                    : interstellarPosition(system);
            String starId = systemId + "/star";
            result.add(new BodySpec(
                    starId,
                    system.customName().isBlank() ? system.name() : system.customName(),
                    starPosition,
                    "",
                    system.starRadiusEarths() * EARTH_RADIUS_KILOMETERS / KILOMETERS_PER_BLOCK,
                    system.solar() ? 0xFFFFFF : system.starColor(),
                    true,
                    0.0D,
                    0.0D,
                    0.0D
            ));

            Map<String, String> planetIds = new HashMap<>();
            Map<String, String> moonIds = new HashMap<>();
            for (PlanetSnapshot planet : system.planets()) {
                String planetId = systemId + "/planet/" + idPart(planet.name());
                planetIds.put(idPart(planet.name()), planetId);
                result.add(new BodySpec(
                        planetId,
                        planet.customName().isBlank() ? planet.name() : planet.customName(),
                        starPosition,
                        starId,
                        planet.radiusEarths() * EARTH_RADIUS_KILOMETERS / KILOMETERS_PER_BLOCK,
                        planet.mapColor(),
                        false,
                        planet.orbitalDistanceAu(),
                        planet.orbitalSpeedKmPerSecond(),
                        planet.orbitalPhaseRadians()
                ));
                for (MoonSnapshot moon : planet.moons()) {
                    String moonId = systemId + "/moon/" + idPart(moon.parentPlanet()) + "/" + idPart(moon.name());
                    String parentId = moonIds.getOrDefault(
                            idPart(moon.parentPlanet()),
                            planetIds.getOrDefault(idPart(moon.parentPlanet()), planetId)
                    );
                    result.add(new BodySpec(
                            moonId,
                            moon.customName().isBlank() ? moon.name() : moon.customName(),
                            starPosition,
                            parentId,
                            moon.radiusEarths() * EARTH_RADIUS_KILOMETERS / KILOMETERS_PER_BLOCK,
                            moon.mapColor(),
                            false,
                            moon.orbitalDistanceAu(),
                            moon.orbitalSpeedKmPerSecond(),
                            moon.orbitalPhaseRadians()
                    ));
                    moonIds.put(idPart(moon.name()), moonId);
                }
            }
        }
        return result;
    }

    private static Vec3 interstellarPosition(StarSystemSnapshot system) {
        double x = system.mapXLightYears();
        double z = system.mapYLightYears();
        double distance = system.distanceFromEarthLightYears();
        if (!Double.isFinite(distance) || distance <= 0.001D) {
            distance = Math.hypot(x, z);
        }
        if (!Double.isFinite(distance) || distance <= 0.001D) {
            double angle = Math.toRadians(Math.floorMod(system.name().hashCode(), 360));
            x = Math.cos(angle);
            z = Math.sin(angle);
            distance = 1.0D;
        }
        double length = Math.hypot(x, z);
        return SOLAR_ORIGIN.add(
                x / length * distance * LIGHT_YEAR_TO_BLOCKS,
                0.0D,
                z / length * distance * LIGHT_YEAR_TO_BLOCKS
        );
    }

    private static Vec3 safeWorldPosition(Vec3 position) {
        double horizontal = Math.hypot(position.x - SOLAR_ORIGIN.x, position.z - SOLAR_ORIGIN.z);
        if (!Double.isFinite(horizontal)) {
            return SOLAR_ORIGIN;
        }
        if (horizontal <= MAX_WORLD_RADIUS_BLOCKS) {
            return position;
        }
        double scale = MAX_WORLD_RADIUS_BLOCKS / horizontal;
        return new Vec3(
                SOLAR_ORIGIN.x + (position.x - SOLAR_ORIGIN.x) * scale,
                position.y,
                SOLAR_ORIGIN.z + (position.z - SOLAR_ORIGIN.z) * scale
        );
    }

    private static String idPart(String value) {
        if (value == null || value.isBlank()) {
            return "unknown";
        }
        return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
    }

    private record BodySpec(
            String id,
            String name,
            Vec3 anchor,
            String parentId,
            double radiusBlocks,
            int color,
            boolean star,
            double orbitalDistanceAu,
            double orbitalSpeedKmPerSecond,
            double phaseRadians
    ) {
    }
}
