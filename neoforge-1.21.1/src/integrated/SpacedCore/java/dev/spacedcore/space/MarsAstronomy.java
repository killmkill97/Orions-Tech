package dev.spacedcore.space;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** Approximate J2000-based sky ephemeris for the surface of Mars. */
public final class MarsAstronomy {
    public static final double TICKS_PER_MARS_SOL = 24_000.0D;

    private static final double TAU = Math.PI * 2.0D;
    private static final double SECONDS_PER_MARS_SOL = 88_775.244D;
    private static final double SECONDS_PER_MARS_SIDEREAL_DAY = 88_642.663D;
    private static final double KILOMETERS_PER_AU = 149_597_870.7D;
    private static final double EARTH_RADIUS_KM = 6_371.0D;
    private static final double MARS_RADIUS_KM = 3_389.5D;
    private static final double SUN_RADIUS_KM = 696_340.0D;
    private static final double MARS_OBLIQUITY = Math.toRadians(25.19D);
    private static final double EARTH_OBLIQUITY = Math.toRadians(23.4392911D);

    private static final List<PlanetSnapshot> PLANETS = SolarSystemCatalog.snapshot().planets().subList(0, 8);
    private static final PlanetSnapshot MARS = PLANETS.stream()
            .filter(planet -> "mars".equals(planet.name()))
            .findFirst()
            .orElseThrow();
    /** Set the chosen landing meridian so Minecraft time zero begins at local dawn. */
    private static final double MARS_PRIME_MERIDIAN_AT_EPOCH = primeMeridianAtEpoch();

    private MarsAstronomy() {
    }

    public static SkyState skyAt(double gameTick) {
        double elapsedSeconds = gameTick / TICKS_PER_MARS_SOL * SECONDS_PER_MARS_SOL;
        Vec3 marsPosition = heliocentricPosition(MARS, elapsedSeconds);
        LocalFrame frame = localFrame(elapsedSeconds);
        Vec3 marsCenterEquatorial = toMarsEquatorial(marsPosition);
        Vec3 observerPosition = marsCenterEquatorial.add(frame.up().scale(MARS_RADIUS_KM / KILOMETERS_PER_AU));

        Vec3 sunFromMars = toMarsEquatorial(marsPosition.scale(-1.0D))
                .subtract(frame.up().scale(MARS_RADIUS_KM / KILOMETERS_PER_AU));
        Horizontal sun = horizontal(sunFromMars.normalize(), frame);
        double sunDistanceKm = sunFromMars.length() * KILOMETERS_PER_AU;
        double sunAngularRadius = angularRadius(SUN_RADIUS_KM, sunDistanceKm);

        List<CelestialPosition> bodies = new ArrayList<>();
        for (PlanetSnapshot planet : PLANETS) {
            if ("mars".equals(planet.name())) {
                continue;
            }
            Vec3 planetPosition = heliocentricPosition(planet, elapsedSeconds);
            addBody(bodies, planet.name(), planet.mapColor(), planet.radiusEarths(),
                    planetPosition, observerPosition, frame);

            for (MoonSnapshot moon : planet.moons()) {
                double orbitRadiusKm = moon.orbitalDistanceAu() * KILOMETERS_PER_AU;
                double orbitAngle = moon.orbitalPhaseRadians()
                        + angularSpeed(moon.orbitalSpeedKmPerSecond(), orbitRadiusKm) * elapsedSeconds;
                Vec3 moonOffset = new Vec3(
                        Math.cos(orbitAngle) * orbitRadiusKm / KILOMETERS_PER_AU,
                        Math.sin(orbitAngle) * orbitRadiusKm / KILOMETERS_PER_AU,
                        0.0D
                );
                Vec3 moonPosition = planetPosition.add(moonOffset);
                addBody(bodies, moon.name(), moon.mapColor(), moon.radiusEarths(),
                        moonPosition, observerPosition, frame);
            }
        }

        return new SkyState(
                sun.azimuthDegrees(),
                sun.altitudeDegrees(),
                sunAngularRadius,
                sunDistanceKm,
                List.copyOf(bodies)
        );
    }

    /** Projects the registered J2000 equatorial star catalog into the Mars local horizon. */
    public static LunarAstronomy.FixedSkyPosition fixedSkyAt(
            double gameTick,
            FixedCelestialCatalog.Definition definition
    ) {
        if (definition == null) {
            return new LunarAstronomy.FixedSkyPosition(0.0D, -90.0D);
        }
        double rightAscension = Math.toRadians(definition.rightAscensionHours() * 15.0D);
        double declination = Math.toRadians(definition.declinationDegrees());
        Vec3 equatorial = new Vec3(
                Math.cos(declination) * Math.cos(rightAscension),
                Math.cos(declination) * Math.sin(rightAscension),
                Math.sin(declination)
        );
        Vec3 ecliptic = rotateX(equatorial, -EARTH_OBLIQUITY);
        Vec3 marsEquatorial = rotateX(ecliptic, MARS_OBLIQUITY);
        double elapsedSeconds = gameTick / TICKS_PER_MARS_SOL * SECONDS_PER_MARS_SOL;
        Horizontal position = horizontal(marsEquatorial, localFrame(elapsedSeconds));
        return new LunarAstronomy.FixedSkyPosition(position.azimuthDegrees(), position.altitudeDegrees());
    }

    private static void addBody(
            List<CelestialPosition> output,
            String name,
            int color,
            double radiusEarths,
            Vec3 heliocentricPosition,
            Vec3 observerPosition,
            LocalFrame frame
    ) {
        Vec3 bodyPosition = toMarsEquatorial(heliocentricPosition);
        Vec3 relative = bodyPosition.subtract(observerPosition);
        double distanceKm = relative.length() * KILOMETERS_PER_AU;
        if (distanceKm <= 1.0D) {
            return;
        }

        Horizontal position = horizontal(relative, frame);
        Vec3 bodyToSun = bodyPosition.scale(-1.0D).normalize();
        Vec3 bodyToObserver = observerPosition.subtract(bodyPosition).normalize();
        double illumination = clamp01((1.0D + bodyToSun.dot(bodyToObserver)) * 0.5D);
        double positionAngle = sunPositionAngle(bodyToSun, position, frame);
        output.add(new CelestialPosition(
                name,
                color,
                position.azimuthDegrees(),
                position.altitudeDegrees(),
                angularRadius(radiusEarths * EARTH_RADIUS_KM, distanceKm),
                illumination,
                positionAngle,
                distanceKm
        ));
    }

    private static Vec3 heliocentricPosition(PlanetSnapshot planet, double elapsedSeconds) {
        double distanceKm = planet.orbitalDistanceAu() * KILOMETERS_PER_AU;
        double longitude = planet.orbitalPhaseRadians()
                + angularSpeed(planet.orbitalSpeedKmPerSecond(), distanceKm) * elapsedSeconds;
        double distanceAu = planet.orbitalDistanceAu();
        return new Vec3(distanceAu * Math.cos(longitude), distanceAu * Math.sin(longitude), 0.0D);
    }

    private static double angularSpeed(double speedKmPerSecond, double radiusKm) {
        return radiusKm <= 0.0D ? 0.0D : speedKmPerSecond / radiusKm;
    }

    private static double angularRadius(double radiusKm, double distanceKm) {
        return Math.toDegrees(Math.atan2(radiusKm, Math.max(1.0D, distanceKm)));
    }

    private static LocalFrame localFrame(double elapsedSeconds) {
        double marsPositionAngle = MARS_PRIME_MERIDIAN_AT_EPOCH
                + TAU * elapsedSeconds / SECONDS_PER_MARS_SIDEREAL_DAY;
        Vec3 up = new Vec3(Math.cos(marsPositionAngle), Math.sin(marsPositionAngle), 0.0D);
        Vec3 east = new Vec3(-Math.sin(marsPositionAngle), Math.cos(marsPositionAngle), 0.0D);
        Vec3 north = new Vec3(0.0D, 0.0D, 1.0D);
        return new LocalFrame(up, east, north);
    }

    private static double primeMeridianAtEpoch() {
        Vec3 sunFromMars = toMarsEquatorial(heliocentricPosition(MARS, 0.0D).scale(-1.0D));
        return Math.atan2(sunFromMars.y, sunFromMars.x) - Math.PI * 0.5D;
    }

    private static Vec3 toMarsEquatorial(Vec3 ecliptic) {
        return rotateX(ecliptic, MARS_OBLIQUITY);
    }

    private static Vec3 rotateX(Vec3 vector, double angle) {
        double cosine = Math.cos(angle);
        double sine = Math.sin(angle);
        return new Vec3(
                vector.x,
                vector.y * cosine - vector.z * sine,
                vector.y * sine + vector.z * cosine
        );
    }

    private static Horizontal horizontal(Vec3 direction, LocalFrame frame) {
        Vec3 unit = direction.normalize();
        double altitude = Math.asin(clamp(unit.dot(frame.up()), -1.0D, 1.0D));
        double azimuth = Math.atan2(unit.dot(frame.east()), unit.dot(frame.north()));
        return new Horizontal(wrapDegrees(Math.toDegrees(azimuth)), Math.toDegrees(altitude));
    }

    private static double sunPositionAngle(Vec3 sunFromBody, Horizontal body, LocalFrame frame) {
        double azimuth = Math.toRadians(body.azimuthDegrees());
        double altitude = Math.toRadians(body.altitudeDegrees());
        Vec3 bodyDirection = frame.east().scale(Math.cos(altitude) * Math.sin(azimuth))
                .add(frame.north().scale(Math.cos(altitude) * Math.cos(azimuth)))
                .add(frame.up().scale(Math.sin(altitude)));
        Vec3 screenRight = frame.east().scale(Math.cos(azimuth))
                .subtract(frame.north().scale(Math.sin(azimuth))).normalize();
        Vec3 screenDown = frame.east().scale(Math.sin(azimuth) * Math.sin(altitude))
                .add(frame.north().scale(Math.cos(azimuth) * Math.sin(altitude)))
                .subtract(frame.up().scale(Math.cos(altitude))).normalize();
        Vec3 sunTangent = sunFromBody.subtract(bodyDirection.scale(sunFromBody.dot(bodyDirection)));
        if (sunTangent.lengthSqr() < 1.0E-12D) {
            return 0.0D;
        }
        return wrapDegrees(Math.toDegrees(Math.atan2(sunTangent.dot(screenDown), sunTangent.dot(screenRight))));
    }

    private static double wrapDegrees(double value) {
        double wrapped = value % 360.0D;
        return wrapped < 0.0D ? wrapped + 360.0D : wrapped;
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static double clamp01(double value) {
        return clamp(value, 0.0D, 1.0D);
    }

    public record SkyState(
            double sunAzimuthDegrees,
            double sunAltitudeDegrees,
            double sunAngularRadiusDegrees,
            double sunDistanceKm,
            List<CelestialPosition> bodies
    ) {
    }

    public record CelestialPosition(
            String name,
            int color,
            double azimuthDegrees,
            double altitudeDegrees,
            double angularRadiusDegrees,
            double illumination,
            double sunPositionAngleDegrees,
            double distanceKm
    ) {
    }

    private record Horizontal(double azimuthDegrees, double altitudeDegrees) {
    }

    private record LocalFrame(Vec3 up, Vec3 east, Vec3 north) {
    }
}
