package dev.spacedcore.space;

import dev.spacedcore.SpacedCore;
import dev.spacedcore.space.PlanetaryTravelRoute.Body;
import dev.spacedcore.space.PlanetaryTravelRoute.Kind;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** One persistent dimension per catalog body. Display names and station locations never identify a level. */
public final class OrbitDimensions {
    public static final ResourceLocation EFFECTS = ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "orbit");
    public static final double ALTITUDE_METRES = 400_000;
    private static final String PREFIX = "orbit/";
    private static final Map<ResourceKey<Level>, Anchor> SOLAR = solarIndex();

    private OrbitDimensions() {}

    public static boolean isOrbit(ResourceKey<Level> dimension) {
        return dimension != null && dimension.location().getNamespace().equals(SpacedCore.MOD_ID)
                && dimension.location().getPath().startsWith(PREFIX);
    }

    public static ResourceKey<Level> key(String system, String body) {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID,
                PREFIX + segment(system) + "/" + segment(body)));
    }

    // Preserve case and punctuation in generated catalog IDs without allowing path traversal or collisions.
    private static String segment(String name) {
        if (name.matches("[a-z0-9][a-z0-9_-]*")) return name;
        return "_" + HexFormat.of().formatHex(name.getBytes(StandardCharsets.UTF_8));
    }

    private static Map<ResourceKey<Level>, Anchor> solarIndex() {
        Map<ResourceKey<Level>, Anchor> index = new HashMap<>();
        for (var planet : SpaceTravelTrajectory.SOLAR.planets()) {
            Anchor primary = new Anchor("sol", planet, null);
            index.put(primary.orbit(), primary);
            index.put(DynamicPlanetDimensionManager.solarPlanetDimensionKey(planet.name()), primary);
            if (planet.name().equals("mars")) {
                // Old linkers used the runtime key before Mars became a static dimension.
                index.put(ResourceKey.create(Registries.DIMENSION,
                        ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "planet/mars")), primary);
            }
            if (primary.surface() != null) index.put(primary.surface(), primary);
            for (var moon : planet.moons()) {
                Anchor satellite = new Anchor("sol", planet, moon);
                index.put(satellite.orbit(), satellite);
                if (satellite.surface() != null) index.put(satellite.surface(), satellite);
            }
        }
        return Map.copyOf(index);
    }

    public static Anchor solar(ResourceKey<Level> dimension) {
        return dimension == null ? null : SOLAR.get(dimension);
    }

    public static Anchor find(MinecraftServer server, ResourceKey<Level> dimension) {
        if (dimension == null) return null;
        Anchor solar = solar(dimension);
        if (solar != null || server == null || server.overworld() == null) return solar;
        boolean orbit = isOrbit(dimension);
        for (var system : SpaceSavedData.get(server.overworld()).systems()) {
            if (orbit && !dimension.location().getPath().startsWith(PREFIX + segment(system.name()) + "/")) continue;
            for (var planet : system.planets()) {
                if (dimension.equals(orbit ? key(system.name(), planet.name()) : DynamicPlanetDimensionManager.dimensionKey(planet))) {
                    return new Anchor(system.name(), PlanetSnapshot.from(planet), null);
                }
                if (orbit) {
                    for (var moon : planet.moons()) {
                        if (dimension.equals(key(system.name(), moon.name()))) {
                            return new Anchor(system.name(), PlanetSnapshot.from(planet), MoonSnapshot.from(moon));
                        }
                    }
                }
            }
        }
        return null;
    }

    public static ResourceKey<Level> surface(MinecraftServer server, ResourceKey<Level> dimension) {
        Anchor anchor = find(server, dimension);
        return anchor == null ? null : anchor.surface();
    }

    /** Only create dimensions whose stable IDs still occur in this world's catalog. */
    public static ServerLevel ensure(MinecraftServer server, ResourceKey<Level> dimension) {
        if (server == null || dimension == null || !server.isSameThread()) return null;
        ServerLevel loaded = server.getLevel(dimension);
        if (loaded != null) return loaded;
        if (dimension.equals(DynamicPlanetDimensionManager.spaceTravelDimensionKey())) {
            return DynamicPlanetDimensionManager.ensureSpaceTravelLevel(server);
        }
        Anchor anchor = find(server, dimension);
        if (anchor == null) return null;
        if (isOrbit(dimension)) return DynamicPlanetDimensionManager.ensureOrbitLevel(server, dimension);
        if (anchor.moon() != null) return DynamicPlanetDimensionManager.ensureMoonLevel(server);
        if (anchor.system().equals("sol")) {
            if (anchor.planet().name().equals("earth")) return server.overworld();
            return DynamicPlanetDimensionManager.ensureSolarPlanetLevel(server, anchor.planet());
        }
        for (var system : SpaceSavedData.get(server.overworld()).systems()) {
            if (!anchor.system().equals(system.name())) continue;
            for (var planet : system.planets()) {
                if (anchor.planet().name().equals(planet.name())) return DynamicPlanetDimensionManager.ensureLevel(server, planet);
            }
        }
        return null;
    }

    /** Fall back to the nearest solid planet in the same star system, then Earth. */
    public static ServerLevel nearestSurface(MinecraftServer server, ResourceKey<Level> dimension) {
        Anchor anchor = find(server, dimension);
        if (anchor == null) return server.overworld();
        ServerLevel own = ensure(server, anchor.surface());
        if (own != null) return own;
        List<PlanetSnapshot> planets = anchor.system().equals("sol") ? SpaceTravelTrajectory.SOLAR.planets()
                : SpaceSavedData.get(server.overworld()).systems().stream().filter(s -> s.name().equals(anchor.system()))
                        .flatMap(s -> s.planets().stream()).map(PlanetSnapshot::from).toList();
        double seconds = server.overworld().getGameTime() / 20.0;
        Vec3 origin = SpaceTravelTrajectory.positionMetres(anchor.body(dimension), seconds);
        return planets.stream().map(planet -> new Anchor(anchor.system(), planet, null))
                .filter(candidate -> candidate.surface() != null)
                .sorted(Comparator.comparingDouble(candidate -> origin.distanceToSqr(
                        SpaceTravelTrajectory.positionMetres(candidate.body(candidate.surface()), seconds))))
                .map(candidate -> ensure(server, candidate.surface())).filter(Objects::nonNull)
                .findFirst().orElseGet(server::overworld);
    }

    public record Anchor(String system, PlanetSnapshot planet, MoonSnapshot moon) {
        public String name() { return moon == null ? planet.name() : moon.name(); }

        public ResourceKey<Level> orbit() { return key(system, name()); }

        public ResourceKey<Level> surface() {
            if (moon != null) {
                return system.equals("sol") && moon.name().equals("moon") ? DynamicPlanetDimensionManager.moonDimensionKey() : null;
            }
            if (planet.planetType().endsWith(":gas_giant")) return null;
            if (system.equals("sol") && planet.name().equals("earth")) return Level.OVERWORLD;
            return DynamicPlanetDimensionManager.solarPlanetDimensionKey(planet.name());
        }

        public Body body(ResourceKey<Level> dimension) {
            Kind kind = system.equals("sol") && planet.name().equals("earth") ? Kind.EARTH : Kind.PLANET;
            Body parent = new Body(moon == null ? dimension : key(system, planet.name()), kind,
                    planet.radiusEarths(), planet.mapColor(), planet.orbitalDistanceAu(),
                    planet.orbitalSpeedKmPerSecond(), planet.orbitalPhaseRadians());
            if (moon == null) return parent;
            // A moon can itself have a satellite, for instance Discedo around Usia.
            if (!moon.parentPlanet().equals(planet.name())) {
                for (var candidate : planet.moons()) {
                    if (candidate.name().equals(moon.parentPlanet())) {
                        parent = satellite(key(system, candidate.name()), candidate, parent);
                        break;
                    }
                }
            }
            return satellite(dimension, moon, parent);
        }

        private static Body satellite(ResourceKey<Level> dimension, MoonSnapshot moon, Body parent) {
            return new Body(dimension, Kind.MOON, moon.radiusEarths(), moon.mapColor(), moon.orbitalDistanceAu(),
                    moon.orbitalSpeedKmPerSecond(), moon.orbitalPhaseRadians(), parent);
        }
    }
}
