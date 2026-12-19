package dev.spacedcore.space;

import net.minecraft.world.phys.Vec3;

/** Shared baseline direction for the interplanetary travel presentation. */
public final class SpaceTravelTrajectory {
    public static final float DESTINATION_YAW_DEGREES = 42.0F;
    /** Fallback travel direction stays level with the horizontal orbital disk. */
    public static final float DESTINATION_PITCH_DEGREES = 90.0F;
    public static final double CELESTIAL_RENDER_DISTANCE = 100.0D;
    private static final double EARTH_MOON_DISTANCE_KM = 384_400.0D;
    private static final double MOON_ORBITAL_SPEED_KM_PER_SECOND = 1.022D;
    private static final double KILOMETERS_PER_AU = 149_597_870.7D;
    private static final double SECONDS_PER_TICK = 1.0D / 20.0D;
    private static final Vec3 ORBITAL_BASIS_U = new Vec3(1.0D, 0.0D, 0.0D);
    private static final Vec3 ORBITAL_BASIS_V = new Vec3(0.0D, 0.0D, 1.0D);
    private static final Vec3 DESTINATION_DIRECTION = direction(
            DESTINATION_YAW_DEGREES,
            DESTINATION_PITCH_DEGREES
    );

    private SpaceTravelTrajectory() {
    }

    public static Vec3 destinationDirection() {
        return DESTINATION_DIRECTION;
    }

    public static float routeOrbitDegrees(long gameTime, float partialTick) {
        double worldSeconds = (gameTime + partialTick) * SECONDS_PER_TICK;
        double orbitalRadians = worldSeconds * MOON_ORBITAL_SPEED_KM_PER_SECOND / EARTH_MOON_DISTANCE_KM;
        return (float) Math.toDegrees(orbitalRadians);
    }

    public static Vec3 destinationDirection(long gameTime, float partialTick) {
        return direction(
                DESTINATION_YAW_DEGREES + routeOrbitDegrees(gameTime, partialTick),
                DESTINATION_PITCH_DEGREES
        );
    }

    /**
     * Returns the direction from the route origin to its destination at the
     * current orbital phase.  The old presentation used one fixed yaw for all
     * destinations, which made rockets appear to fly sideways for most
     * planetary routes.
     */
    public static Vec3 routeDirection(PlanetaryTravelRoute route, long gameTime, float partialTick) {
        if (route == null) {
            return destinationDirection(gameTime, partialTick);
        }
        double elapsedSeconds = (gameTime + partialTick) * SECONDS_PER_TICK;
        Vec3 origin = heliocentricPosition(route.origin(), elapsedSeconds);
        Vec3 destination = heliocentricPosition(route.destination(), elapsedSeconds);
        Vec3 routeVector = destination.subtract(origin);
        return routeVector.lengthSqr() <= 1.0E-8D
                ? destinationDirection(gameTime, partialTick)
                : routeVector.normalize();
    }

    public static Vec3 directionToDestination(
            Vec3 cameraPosition,
            Vec3 rocketCenter,
            long gameTime,
            float partialTick
    ) {
        Vec3 destinationDirection = destinationDirection(gameTime, partialTick);
        Vec3 destinationCenter = cameraPosition.add(destinationDirection.scale(CELESTIAL_RENDER_DISTANCE));
        Vec3 direction = destinationCenter.subtract(rocketCenter);
        return direction.lengthSqr() <= 1.0E-6D ? destinationDirection : direction.normalize();
    }

    private static Vec3 direction(float yawDegrees, float pitchDegrees) {
        double yaw = Math.toRadians(yawDegrees);
        double pitch = Math.toRadians(pitchDegrees);
        double horizontal = Math.sin(pitch);
        return new Vec3(
                Math.sin(yaw) * horizontal,
                Math.cos(pitch),
                Math.cos(yaw) * horizontal
        ).normalize();
    }

    private static Vec3 heliocentricPosition(PlanetaryTravelRoute.Body body, double elapsedSeconds) {
        if (body.kind() == PlanetaryTravelRoute.Kind.MOON) {
            PlanetSnapshot earth = SolarSystemCatalog.snapshot().planets().get(SolarSystemCatalog.EARTH_INDEX);
            Vec3 earthPosition = orbitalPosition(
                    earth.orbitalDistanceAu(),
                    earth.orbitalSpeedKmPerSecond(),
                    earth.orbitalPhaseRadians(),
                    elapsedSeconds
            );
            return earthPosition.add(orbitalPosition(
                    body.orbitalDistanceAu(),
                    body.orbitalSpeedKmPerSecond(),
                    body.orbitalPhaseRadians(),
                    elapsedSeconds
            ));
        }
        return orbitalPosition(
                body.orbitalDistanceAu(),
                body.orbitalSpeedKmPerSecond(),
                body.orbitalPhaseRadians(),
                elapsedSeconds
        );
    }

    private static Vec3 orbitalPosition(
            double distanceAu,
            double speedKmPerSecond,
            double phase,
            double elapsedSeconds
    ) {
        if (distanceAu <= 0.0D) {
            return Vec3.ZERO;
        }
        double angularVelocity = speedKmPerSecond / (distanceAu * KILOMETERS_PER_AU);
        double angle = phase + elapsedSeconds * angularVelocity;
        return ORBITAL_BASIS_U.scale(Math.cos(angle) * distanceAu)
                .add(ORBITAL_BASIS_V.scale(Math.sin(angle) * distanceAu));
    }
}
