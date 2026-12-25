package dev.spacedcore.space;

import java.util.UUID;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.Level;

/** One orbital clock for the observatory and server-side mining routes. */
public record AsteroidOrbit(double radiusAu, double angle) {
    public static final double SECONDS_PER_REAL_SECOND = 86_400.0;

    public static AsteroidOrbit at(UUID id, long gameTick) {
        double radius = 2.1 + unit(mix64(id.getMostSignificantBits())) * 1.2;
        double phase = unit(mix64(id.getLeastSignificantBits())) * Math.PI * 2;
        return new AsteroidOrbit(radius, phase + gameTick / 20.0 * Math.PI * 2 / (365.25 * Math.pow(radius, 1.5)));
    }

    /** Sample once at launch. The return trip retraces the same leg. */
    public static double distanceMetres(ServerLevel source, UUID target) {
        long tick = source.getGameTime();
        var orbit = at(target, tick);
        if (OrbitDimensions.solar(source.dimension()) == null) {
            double interstellar = PlanetaryTravelRoute.distanceToSolarOrbitMetres(source, orbit.radiusAu);
            if (interstellar > 0) return interstellar;
        }
        return originMetres(source.dimension(), tick).distanceTo(
                SpaceTravelTrajectory.orbitMetres(orbit.radiusAu, 0, orbit.angle, 0));
    }

    public static Vec3 originMetres(ResourceKey<Level> dimension, double gameTick) {
        var origin = OrbitDimensions.solar(dimension);
        // Unmapped dimensions use the Earth marker on the solar map.
        if (origin == null) origin = OrbitDimensions.solar(Level.OVERWORLD);
        return SpaceTravelTrajectory.positionMetres(origin.body(dimension),
                gameTick / 20.0 * SECONDS_PER_REAL_SECOND);
    }

    private static long mix64(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    private static double unit(long value) {
        return (value >>> 11) * 0x1.0p-53;
    }
}
