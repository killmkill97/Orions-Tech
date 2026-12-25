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
public record PlanetaryTravelRoute(Body origin, Body destination, boolean isSurfaceTransfer) {
    private static final double AU_KILOMETERS = 149_597_870.7D;
    private static final double EARTH_MOON_DISTANCE_AU = 384_400.0D / AU_KILOMETERS;
    private static final double EARTH_MOON_TRAVEL_SECONDS = 10.0D;
    private static final double KILOMETERS_PER_LIGHT_YEAR = 9_460_730_472_580.8D;
    private static final int DEFAULT_TRAVEL_DURATION_TICKS = 20 * 20;

    public PlanetaryTravelRoute(Body origin, Body destination) {
        this(origin, destination, false);
    }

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
                || (originDimension.equals(destinationDimension) && !OrbitDimensions.isOrbit(originDimension))) {
            return Optional.empty();
        }
        var origin = OrbitDimensions.find(server, originDimension);
        var destination = OrbitDimensions.find(server, destinationDimension);
        if (origin == null || destination == null) return Optional.empty();
        return Optional.of(new PlanetaryTravelRoute(origin.body(originDimension), destination.body(destinationDimension),
                origin.system().equals(destination.system()) && origin.name().equals(destination.name())));
    }

    public static PlanetaryTravelRoute legacyEarthToMoon() {
        var moon = DynamicPlanetDimensionManager.moonDimensionKey();
        return new PlanetaryTravelRoute(OrbitDimensions.solar(Level.OVERWORLD).body(Level.OVERWORLD),
                OrbitDimensions.solar(moon).body(moon));
    }

    public static PlanetaryTravelRoute legacyMoonToEarth() {
        var route = legacyEarthToMoon();
        return new PlanetaryTravelRoute(route.destination(), route.origin());
    }

    public ServerLevel ensureDestinationLevel(MinecraftServer server) {
        return OrbitDimensions.ensure(server, destination.dimension());
    }

    /**
     * Uses the same distance model shown by the observatory: an Earth–Moon
     * trip is ten seconds, with all other routes scaled by their catalogued
     * AU/light-year separation.  This is kept on the route so the server's
     * flight state and the observatory do not silently disagree.
     */
    public double distanceMetres(MinecraftServer server, double seconds) {
        TravelOrigin from = locate(server, origin.dimension());
        TravelOrigin to = locate(server, destination.dimension());
        if (from != null && to != null && !from.systemName().equals(to.systemName())) {
            return interstellarDistanceAu(server, from, to) * SpaceTravelTrajectory.AU_METRES;
        }
        return SpaceTravelTrajectory.distanceMetres(this, seconds);
    }

    static double distanceToSolarOrbitMetres(ServerLevel source, double orbitalRadiusAu) {
        TravelOrigin from = locate(source.getServer(), source.dimension());
        if (from == null) return 0;
        var target = new TravelOrigin("sol", "asteroid", orbitalRadiusAu, null, 0);
        return interstellarDistanceAu(source.getServer(), from, target) * SpaceTravelTrajectory.AU_METRES;
    }

    private static double interstellarDistanceAu(MinecraftServer server, TravelOrigin from, TravelOrigin to) {
        StarSystemData sourceSystem = findSystem(server, from.systemName());
        StarSystemData targetSystem = findSystem(server, to.systemName());
        double sourceLightYears = sourceSystem == null ? 0.0D : sourceSystem.distanceFromEarthLightYears();
        double targetLightYears = targetSystem == null ? 0.0D : targetSystem.distanceFromEarthLightYears();
        return Math.abs(targetLightYears - sourceLightYears) * KILOMETERS_PER_LIGHT_YEAR / AU_KILOMETERS
                + from.orbitalDistanceAu() + to.orbitalDistanceAu();
    }

    public int travelDurationTicks(MinecraftServer server) {
        if (isSurfaceTransfer) return 200;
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
            distanceAu = interstellarDistanceAu(server, from, to);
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
        tag.putBoolean("LocalTransfer", isSurfaceTransfer);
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
                ? Optional.of(new PlanetaryTravelRoute(origin.get(), destination.get(), tag.getBoolean("LocalTransfer")))
                : Optional.empty();
    }

    private static TravelOrigin locate(MinecraftServer server, ResourceKey<Level> dimension) {
        var anchor = OrbitDimensions.find(server, dimension);
        if (anchor == null) return null;
        var planet = anchor.planet();
        var moon = anchor.moon();
        return new TravelOrigin(anchor.system(), planet.name(), planet.orbitalDistanceAu(),
                moon == null ? null : moon.name(), moon == null ? 0 : moon.orbitalDistanceAu());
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
            double orbitalPhaseRadians,
            Body parent
    ) {
        public Body(ResourceKey<Level> dimension, Kind kind, double radiusEarths, int mapColor, double distanceAu,
                    double speed, double phase) {
            this(dimension, kind, radiusEarths, mapColor, distanceAu, speed, phase, null);
        }

        public Body(ResourceKey<Level> dimension, Kind kind, double radiusEarths, int mapColor) {
            this(dimension, kind, radiusEarths, mapColor, 0.0D, 0.0D, 0.0D);
        }

        public Body {
            if (dimension == null || kind == null) {
                throw new IllegalArgumentException("Planetary body dimension and kind cannot be null");
            }
            radiusEarths = Math.clamp(radiusEarths, 0.0001D, 1_000.0D);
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
            if (parent != null) tag.put("Parent", parent.save());
            return tag;
        }

        private static Optional<Body> load(CompoundTag tag) {
            return load(tag, 2);
        }

        private static Optional<Body> load(CompoundTag tag, int remainingParents) {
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
                    tag.getDouble("OrbitalPhaseRadians"),
                    remainingParents > 0 && tag.contains("Parent", Tag.TAG_COMPOUND)
                            ? load(tag.getCompound("Parent"), remainingParents - 1).orElse(null) : null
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
