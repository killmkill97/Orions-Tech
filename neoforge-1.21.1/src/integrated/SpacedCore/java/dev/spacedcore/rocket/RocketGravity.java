package dev.spacedcore.rocket;

import dev.spacedcore.space.CelestialMass;
import dev.spacedcore.space.OrbitDimensions;
import dev.spacedcore.space.PlanetModel;
import dev.spacedcore.space.SpaceEvents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

/** Fixed-point Earth gravity. Divisible by six and by the catalog's milli-g scale. */
final class RocketGravity {
    static final int EARTH = 60_000_000;

    private RocketGravity() {}

    static int at(MinecraftServer server, ResourceKey<Level> dimension) {
        var anchor = OrbitDimensions.find(server, dimension);
        if (anchor == null) return EARTH;
        var moon = anchor.moon();
        double surface;
        if (moon == null) {
            surface = anchor.planet().gravityMilliG() / 1000.0;
        } else if ("sol".equals(anchor.system()) && "moon".equals(moon.name())) {
            surface = SpaceEvents.MOON_GRAVITY_MULTIPLIER;
        } else {
            double mass = moon.massKilograms().doubleValue() / CelestialMass.EARTH_MASS_KILOGRAMS.doubleValue();
            surface = mass / (moon.radiusEarths() * moon.radiusEarths());
        }
        if (OrbitDimensions.isOrbit(dimension)) {
            var body = anchor.body(dimension);
            double radius = PlanetModel.forBody(body).radiusOr(body.radiusEarths());
            double ratio = radius / (radius + OrbitDimensions.ALTITUDE_METRES);
            surface *= ratio * ratio;
        }
        if (!Double.isFinite(surface) || surface <= 0) return EARTH;
        return Math.clamp(Math.round(surface * EARTH), 1, Integer.MAX_VALUE);
    }

    static int liftLimit(int engines, boolean ion, int gravity) {
        long lift = (long) engines * RocketFlight.BLOCKS_PER_ENGINE * EARTH;
        return Math.clamp(lift / gravity / (ion ? IonDrive.LIFT_DIVISOR : 1), 0, Integer.MAX_VALUE);
    }
}
