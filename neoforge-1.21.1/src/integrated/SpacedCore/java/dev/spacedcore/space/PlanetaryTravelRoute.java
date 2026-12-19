package dev.spacedcore.space;

import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/** A validated route between two dimensions represented by the planetary catalog. */
public record PlanetaryTravelRoute(Body origin, Body destination) {
    private static final double AU_KILOMETERS = 149_597_870.7D;
    private static final double EARTH_MOON_DISTANCE_AU = 384_400.0D / AU_KILOMETERS;
    private static final double EARTH_MOON_TRAVEL_SECONDS = 10.0D;
    private static final double KILOMETERS_PER_LIGHT_YEAR = 9_460_730_472_580.8D;
    private static final int DEFAULT_TRAVEL_DURATION_TICKS = 20 * 20;

    public PlanetaryTravelRoute {
        if (origin == null || destination == null) {
            throw new IllegalArgumentException("Planetary travel route bodies cannot be null");
        }
    }

    public static Optional<PlanetaryTravelRoute> resolve(
            MinecraftServer server,
            ResourceKey<Level> originDimension,
            ResourceKey<Level> destinationDimension
    ) {
        if (server == null || originDimension == null || destinationDimension == null
                || originDimension.equals(destinationDimension)) {
            return Optional.empty();
        }
        Optional<Body> origin = resolveBody(server, originDimension);
        Optional<Body> destination = resolveBody(server, destinationDimension);
        return origin.isPresent() && destination.isPresent()
                ? Optional.of(new PlanetaryTravelRoute(origin.get(), destination.get()))
                : Optional.empty();
    }

    public static PlanetaryTravelRoute legacyEarthToMoon() {
        PlanetSnapshot earth = SolarSystemCatalog.snapshot().planets().get(SolarSystemCatalog.EARTH_INDEX);
        MoonSnapshot moon = earth.moons().getFirst();
        return new PlanetaryTravelRoute(
                body(Level.OVERWORLD, Kind.EARTH, earth),
                moonBody(moon)
        );
    }

    public static PlanetaryTravelRoute legacyMoonToEarth() {
        PlanetSnapshot earth = SolarSystemCatalog.snapshot().planets().get(SolarSystemCatalog.EARTH_INDEX);
        MoonSnapshot moon = earth.moons().getFirst();
        return new PlanetaryTravelRoute(
                moonBody(moon),
                body(Level.OVERWORLD, Kind.EARTH, earth)
        );
    }

    public ServerLevel ensureDestinationLevel(MinecraftServer server) {
        if (destination.dimension().equals(Level.OVERWORLD)) {
            return server.overworld();
        }
        if (destination.dimension().equals(DynamicPlanetDimensionManager.moonDimensionKey())) {
            return DynamicPlanetDimensionManager.ensureMoonLevel(server);
        }
        PlanetSnapshot solarPlanet = findSolarPlanet(server, destination.dimension());
        if (solarPlanet != null) {
            return DynamicPlanetDimensionManager.ensureSolarPlanetLevel(server, solarPlanet);
        }
        PlanetData planet = findDynamicPlanet(server, destination.dimension());
        return planet == null ? null : DynamicPlanetDimensionManager.ensureLevel(server, planet);
    }

    /**
     * Uses the same distance model shown by the observatory: an Earth–Moon
     * trip is ten seconds, with all other routes scaled by their catalogued
     * AU/light-year separation.  This is kept on the route so the server's
     * flight state and the observatory do not silently disagree.
     */
    public int travelDurationTicks(MinecraftServer server) {
        TravelOrigin from = locate(server, origin.dimension());
        TravelOrigin to = locate(server, destination.dimension());
        if (from == null || to == null) {
            return DEFAULT_TRAVEL_DURATION_TICKS;
        }
        double distanceAu;
        boolean sameSystem = from.systemName().equals(to.systemName());
        boolean samePlanet = sameSystem && from.planetName().equals(to.planetName());
        boolean sameMoon = samePlanet
                && from.moonName() != null
                && from.moonName().equals(to.moonName());
        if (sameMoon || (samePlanet && from.moonName() == null && to.moonName() == null)) {
            return DEFAULT_TRAVEL_DURATION_TICKS;
        }

        if (sameSystem) {
            distanceAu = Math.abs(to.orbitalDistanceAu() - from.orbitalDistanceAu());
        } else {
            StarSystemData sourceSystem = findSystem(server, from.systemName());
            StarSystemData targetSystem = findSystem(server, to.systemName());
            double sourceLightYears = sourceSystem == null ? 0.0D : sourceSystem.distanceFromEarthLightYears();
            double targetLightYears = targetSystem == null ? 0.0D : targetSystem.distanceFromEarthLightYears();
            double interstellarKilometers = Math.abs(targetLightYears - sourceLightYears)
                    * KILOMETERS_PER_LIGHT_YEAR;
            distanceAu = interstellarKilometers / AU_KILOMETERS
                    + from.orbitalDistanceAu() + to.orbitalDistanceAu();
        }
        if (to.moonName() != null) {
            if (samePlanet && from.moonName() != null) {
                distanceAu += Math.abs(to.moonDistanceAu() - from.moonDistanceAu());
            } else {
                distanceAu += to.moonDistanceAu();
            }
        } else if (samePlanet && from.moonName() != null) {
            distanceAu += from.moonDistanceAu();
        }
        distanceAu = Math.max(EARTH_MOON_DISTANCE_AU, distanceAu);
        double seconds = distanceAu / EARTH_MOON_DISTANCE_AU * EARTH_MOON_TRAVEL_SECONDS;
        long ticks = Math.round(seconds * 20.0D);
        return (int) Math.clamp(ticks, (long) DEFAULT_TRAVEL_DURATION_TICKS, (long) Integer.MAX_VALUE);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.put("Origin", origin.save());
        tag.put("Destination", destination.save());
        return tag;
    }

    public static Optional<PlanetaryTravelRoute> load(CompoundTag tag) {
        if (tag == null || !tag.contains("Origin", Tag.TAG_COMPOUND)
                || !tag.contains("Destination", Tag.TAG_COMPOUND)) {
            return Optional.empty();
        }
        Optional<Body> origin = Body.load(tag.getCompound("Origin"));
        Optional<Body> destination = Body.load(tag.getCompound("Destination"));
        return origin.isPresent() && destination.isPresent()
                ? Optional.of(new PlanetaryTravelRoute(origin.get(), destination.get()))
                : Optional.empty();
    }

    private static Optional<Body> resolveBody(MinecraftServer server, ResourceKey<Level> dimension) {
        if (dimension.equals(Level.OVERWORLD)) {
            PlanetSnapshot earth = SolarSystemCatalog.snapshot().planets().get(SolarSystemCatalog.EARTH_INDEX);
            return Optional.of(body(dimension, Kind.EARTH, earth));
        }
        if (dimension.equals(DynamicPlanetDimensionManager.moonDimensionKey())) {
            PlanetSnapshot earth = SolarSystemCatalog.snapshot().planets().get(SolarSystemCatalog.EARTH_INDEX);
            MoonSnapshot moon = earth.moons().getFirst();
            return Optional.of(moonBody(moon));
        }
        PlanetSnapshot solarPlanet = findSolarPlanet(server, dimension);
        if (solarPlanet != null) {
            return Optional.of(body(dimension, Kind.PLANET, solarPlanet));
        }
        PlanetData planet = findDynamicPlanet(server, dimension);
        return planet == null ? Optional.empty() : Optional.of(body(dimension, Kind.PLANET, planet));
    }

    private static Body body(ResourceKey<Level> dimension, Kind kind, PlanetSnapshot planet) {
        return new Body(
                dimension,
                kind,
                planet.radiusEarths(),
                planet.mapColor(),
                planet.orbitalDistanceAu(),
                planet.orbitalSpeedKmPerSecond(),
                planet.orbitalPhaseRadians()
        );
    }

    private static Body body(ResourceKey<Level> dimension, Kind kind, PlanetData planet) {
        return new Body(
                dimension,
                kind,
                planet.radiusEarths(),
                planet.mapColor(),
                planet.orbitalDistanceAu(),
                planet.orbitalSpeedKmPerSecond(),
                planet.orbitalPhaseRadians()
        );
    }

    private static Body moonBody(MoonSnapshot moon) {
        return new Body(
                DynamicPlanetDimensionManager.moonDimensionKey(),
                Kind.MOON,
                moon.radiusEarths(),
                moon.mapColor(),
                moon.orbitalDistanceAu(),
                moon.orbitalSpeedKmPerSecond(),
                moon.orbitalPhaseRadians()
        );
    }

    private static PlanetSnapshot findSolarPlanet(MinecraftServer server, ResourceKey<Level> dimension) {
        if (dimension == null) {
            return null;
        }
        return SolarSystemCatalog.snapshot().planets().stream()
                .filter(planet -> DynamicPlanetDimensionManager.isSolarPlanetDimension(planet.name(), dimension))
                .findFirst()
                .orElse(null);
    }

    private static PlanetData findDynamicPlanet(MinecraftServer server, ResourceKey<Level> dimension) {
        if (server == null || server.overworld() == null) {
            return null;
        }
        for (StarSystemData system : SpaceSavedData.get(server.overworld()).systems()) {
            for (PlanetData planet : system.planets()) {
                if (DynamicPlanetDimensionManager.dimensionKey(planet).equals(dimension)) {
                    return planet;
                }
            }
        }
        return null;
    }

    private static TravelOrigin locate(MinecraftServer server, ResourceKey<Level> dimension) {
        PlanetSnapshot earth = SolarSystemCatalog.snapshot().planets().get(SolarSystemCatalog.EARTH_INDEX);
        if (dimension.equals(Level.OVERWORLD)) {
            return new TravelOrigin("sol", earth.name(), earth.orbitalDistanceAu(), null, 0.0D);
        }
        if (dimension.equals(DynamicPlanetDimensionManager.moonDimensionKey())) {
            MoonSnapshot moon = earth.moons().getFirst();
            return new TravelOrigin("sol", earth.name(), earth.orbitalDistanceAu(), moon.name(), moon.orbitalDistanceAu());
        }
        PlanetSnapshot solarPlanet = findSolarPlanet(server, dimension);
        if (solarPlanet != null) {
            return new TravelOrigin("sol", solarPlanet.name(), solarPlanet.orbitalDistanceAu(), null, 0.0D);
        }
        return findDynamicLocation(server, dimension);
    }

    private static TravelOrigin findDynamicLocation(MinecraftServer server, ResourceKey<Level> dimension) {
        if (server == null || server.overworld() == null) {
            return null;
        }
        for (StarSystemData system : SpaceSavedData.get(server.overworld()).systems()) {
            for (PlanetData planet : system.planets()) {
                if (DynamicPlanetDimensionManager.dimensionKey(planet).equals(dimension)) {
                    return new TravelOrigin(
                            system.name(),
                            planet.name(),
                            planet.orbitalDistanceAu(),
                            null,
                            0.0D
                    );
                }
            }
        }
        return null;
    }

    private static StarSystemData findSystem(MinecraftServer server, String name) {
        if (server == null || server.overworld() == null || name == null) {
            return null;
        }
        for (StarSystemData system : SpaceSavedData.get(server.overworld()).systems()) {
            if (system.name().equals(name)) {
                return system;
            }
        }
        return null;
    }

    private record TravelOrigin(
            String systemName,
            String planetName,
            double orbitalDistanceAu,
            String moonName,
            double moonDistanceAu
    ) {
    }

    public enum Kind {
        EARTH,
        MOON,
        PLANET;

        private static Kind byName(String name) {
            if (name == null || name.isBlank()) {
                return PLANET;
            }
            try {
                return valueOf(name.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return PLANET;
            }
        }
    }

    public record Body(
            ResourceKey<Level> dimension,
            Kind kind,
            double radiusEarths,
            int mapColor,
            double orbitalDistanceAu,
            double orbitalSpeedKmPerSecond,
            double orbitalPhaseRadians
    ) {
        public Body(ResourceKey<Level> dimension, Kind kind, double radiusEarths, int mapColor) {
            this(dimension, kind, radiusEarths, mapColor, 0.0D, 0.0D, 0.0D);
        }

        public Body {
            if (dimension == null || kind == null) {
                throw new IllegalArgumentException("Planetary body dimension and kind cannot be null");
            }
            radiusEarths = Math.clamp(radiusEarths, 0.01D, 1_000.0D);
            mapColor &= 0xFFFFFF;
            orbitalDistanceAu = Math.max(0.0D, orbitalDistanceAu);
            orbitalSpeedKmPerSecond = Math.max(0.0D, orbitalSpeedKmPerSecond);
            orbitalPhaseRadians = normalizeRadians(orbitalPhaseRadians);
        }

        private CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Dimension", dimension.location().toString());
            tag.putString("Kind", kind.name());
            tag.putDouble("RadiusEarths", radiusEarths);
            tag.putInt("MapColor", mapColor);
            tag.putDouble("OrbitalDistanceAu", orbitalDistanceAu);
            tag.putDouble("OrbitalSpeedKmPerSecond", orbitalSpeedKmPerSecond);
            tag.putDouble("OrbitalPhaseRadians", orbitalPhaseRadians);
            return tag;
        }

        private static Optional<Body> load(CompoundTag tag) {
            ResourceLocation dimensionId = ResourceLocation.tryParse(tag.getString("Dimension"));
            if (dimensionId == null || !tag.contains("RadiusEarths", Tag.TAG_ANY_NUMERIC)) {
                return Optional.empty();
            }
            return Optional.of(new Body(
                    ResourceKey.create(Registries.DIMENSION, dimensionId),
                    Kind.byName(tag.getString("Kind")),
                    tag.getDouble("RadiusEarths"),
                    tag.getInt("MapColor"),
                    tag.getDouble("OrbitalDistanceAu"),
                    tag.getDouble("OrbitalSpeedKmPerSecond"),
                    tag.getDouble("OrbitalPhaseRadians")
            ));
        }
    }

    private static double normalizeRadians(double radians) {
        if (!Double.isFinite(radians)) {
            return 0.0D;
        }
        double normalized = radians % (Math.PI * 2.0D);
        return normalized < 0.0D ? normalized + Math.PI * 2.0D : normalized;
    }
}
