package dev.spacedcore.space;

import net.minecraft.world.phys.Vec3;

/**
 * A compact lunar ephemeris used by the Moon dimension sky renderer.
 *
 * <p>The Minecraft clock is scaled so one 24,000 tick day is one lunar solar
 * day (a synodic month).  The Sun is then calculated from Earth's orbit while
 * the Moon uses its own inclined, eccentric sidereal orbit.  This keeps the
 * changing Earth phase, the lunar day and libration tied to one physical
 * system instead of running two independent sky animations.</p>
 */
public final class LunarAstronomy {
    /** One Minecraft day represents a 29.530589 day lunar solar day. */
    public static final double TICKS_PER_SYNODIC_MONTH = 24_000.0;

    private static final double TAU = Math.PI * 2.0;
    private static final double SYNODIC_MONTH_DAYS = 29.530589;
    private static final double SIDEREAL_MONTH_DAYS = 27.321661;
    private static final double SIDEREAL_YEAR_DAYS = 365.256363;
    private static final double EARTH_SIDEREAL_DAY_DAYS = 0.99726968;

    /** Rotation period used by fixed background stars as seen from the Moon. */
    public static final double TICKS_PER_SIDEREAL_MONTH = TICKS_PER_SYNODIC_MONTH
            * SIDEREAL_MONTH_DAYS / SYNODIC_MONTH_DAYS;
    private static final double TICKS_PER_SIDEREAL_YEAR = TICKS_PER_SIDEREAL_MONTH
            * SIDEREAL_YEAR_DAYS / SIDEREAL_MONTH_DAYS;
    private static final double TICKS_PER_EARTH_ROTATION = TICKS_PER_SYNODIC_MONTH
            * EARTH_SIDEREAL_DAY_DAYS / SYNODIC_MONTH_DAYS;
    private static final double TICKS_PER_NODAL_PRECESSION = TICKS_PER_SIDEREAL_YEAR * 18.60;
    private static final double TICKS_PER_APSIDAL_PRECESSION = TICKS_PER_SIDEREAL_YEAR * 8.85;

    private static final double ASTRONOMICAL_UNIT_KM = 149_597_870.7;
    private static final double SUN_RADIUS_KM = 696_340.0;
    private static final double EARTH_RADIUS_KM = 6_371.0;
    private static final double MOON_SEMI_MAJOR_AXIS_KM = 384_399.0;

    private static final double MOON_ECCENTRICITY = 0.0549;
    private static final double MOON_INCLINATION = radians(5.145);
    private static final double EARTH_ORBIT_ECCENTRICITY = 0.0167086;

    // J2000-like orbital elements.  The world epoch is deliberately arbitrary,
    // but their relationships and rates are astronomical rather than cosmetic.
    private static final double MOON_MEAN_ANOMALY_AT_EPOCH = radians(134.963);
    private static final double MOON_ASCENDING_NODE_AT_EPOCH = radians(125.08);
    private static final double MOON_PERIGEE_LONGITUDE_AT_EPOCH = radians(318.15);
    private static final double EARTH_MEAN_ANOMALY_AT_EPOCH = radians(357.529);
    private static final double EARTH_PERIHELION_LONGITUDE = radians(102.9372);

    /**
     * Fixed landing observatory: 6° north, 76° east on the Moon's near side.
     * It makes the Earth sit naturally above the eastern horizon instead of
     * pinning it to the centre of every infinite Minecraft coordinate.
     */
    private static final double OBSERVATORY_LATITUDE = radians(6.0);
    private static final double OBSERVATORY_LONGITUDE = radians(76.0);
    // Fixed-catalog stars use the same arbitrary but reproducible epoch as the
    // Moon/Sun ephemeris. Their sky rotates once per lunar sidereal month from
    // the chosen near-side observatory instead of being pinned to the camera.
    private static final double FIXED_SKY_SIDEREAL_ANGLE_AT_EPOCH = radians(280.0);

    private LunarAstronomy() {}

    public static SkyState skyAt(double gameTick) {
        double node = MOON_ASCENDING_NODE_AT_EPOCH - TAU * gameTick / TICKS_PER_NODAL_PRECESSION;
        double perigeeLongitude = MOON_PERIGEE_LONGITUDE_AT_EPOCH
                + TAU * gameTick / TICKS_PER_APSIDAL_PRECESSION;
        double meanAnomaly = wrapRadians(MOON_MEAN_ANOMALY_AT_EPOCH
                + TAU * gameTick / TICKS_PER_SIDEREAL_MONTH);

        Vec3 moonPosition = lunarPosition(meanAnomaly, node, perigeeLongitude);
        Vec3 meanMoonPosition = lunarPositionFromTrueAnomaly(meanAnomaly, MOON_SEMI_MAJOR_AXIS_KM, node,
                perigeeLongitude);
        Vec3 orbitalNorth = rotateZ(rotateX(new Vec3(0.0, 0.0, 1.0), MOON_INCLINATION), node).normalize();

        double earthMeanAnomaly = wrapRadians(EARTH_MEAN_ANOMALY_AT_EPOCH
                + TAU * gameTick / TICKS_PER_SIDEREAL_YEAR);
        double earthTrueAnomaly = trueAnomaly(earthMeanAnomaly, EARTH_ORBIT_ECCENTRICITY);
        double sunLongitude = earthTrueAnomaly + EARTH_PERIHELION_LONGITUDE + Math.PI;
        double sunDistance = ASTRONOMICAL_UNIT_KM * (1.0 - EARTH_ORBIT_ECCENTRICITY * EARTH_ORBIT_ECCENTRICITY)
                / (1.0 + EARTH_ORBIT_ECCENTRICITY * Math.cos(earthTrueAnomaly));
        Vec3 sunFromEarth = new Vec3(Math.cos(sunLongitude) * sunDistance, Math.sin(sunLongitude) * sunDistance, 0.0);
        Vec3 sunFromMoon = sunFromEarth.subtract(moonPosition);

        // The lunar globe keeps its mean face toward Earth.  The difference
        // between the true and mean anomaly produces real eccentricity-driven
        // libration, while the inclined orbit adds north/south libration.
        Vec3 earthForward = meanMoonPosition.normalize().scale(-1.0);
        Vec3 eastAtCentre = orbitalNorth.cross(earthForward).normalize();
        LocalFrame frame = observatoryFrame(earthForward, eastAtCentre, orbitalNorth);

        HorizontalPosition sun = horizontal(sunFromMoon.normalize(), frame);
        HorizontalPosition earth = horizontal(moonPosition.normalize().scale(-1.0), frame);
        double earthIllumination = clamp((1.0 + sunFromEarth.normalize().dot(moonPosition.normalize())) * 0.5, 0.0, 1.0);
        double earthSunPositionAngle = earthSunPositionAngle(sunFromEarth.normalize(), earth, frame);

        return new SkyState(
                sun.azimuthDegrees, sun.altitudeDegrees,
                earth.azimuthDegrees, earth.altitudeDegrees,
                earthIllumination,
                wrapDegrees(360.0 * gameTick / TICKS_PER_EARTH_ROTATION),
                degrees(Math.atan2(SUN_RADIUS_KM, sunFromMoon.length())),
                degrees(Math.atan2(EARTH_RADIUS_KM, moonPosition.length())),
                earthSunPositionAngle
        );
    }

    /**
     * Converts a fixed catalog entry's equatorial coordinates to the local
     * horizontal sky at the selected lunar observatory. This is intentionally
     * independent of the dimension's infinite X/Z coordinates, so a named
     * body has one stable constellation position everywhere on the Moon.
     */
    public static FixedSkyPosition fixedSkyAt(double gameTick, FixedCelestialCatalog.Definition definition) {
        if (definition == null) {
            return new FixedSkyPosition(0.0D, -90.0D);
        }
        double rightAscension = radians(definition.rightAscensionHours() * 15.0D);
        double declination = radians(definition.declinationDegrees());
        double localSiderealAngle = wrapRadians(
                FIXED_SKY_SIDEREAL_ANGLE_AT_EPOCH
                        + OBSERVATORY_LONGITUDE
                        + TAU * gameTick / TICKS_PER_SIDEREAL_MONTH
        );
        double hourAngle = wrapRadians(localSiderealAngle - rightAscension);
        double sinAltitude = Math.sin(declination) * Math.sin(OBSERVATORY_LATITUDE)
                + Math.cos(declination) * Math.cos(OBSERVATORY_LATITUDE) * Math.cos(hourAngle);
        double altitude = Math.asin(clamp(sinAltitude, -1.0D, 1.0D));
        double azimuth = Math.atan2(
                -Math.sin(hourAngle) * Math.cos(declination),
                Math.sin(declination) * Math.cos(OBSERVATORY_LATITUDE)
                        - Math.cos(declination) * Math.sin(OBSERVATORY_LATITUDE) * Math.cos(hourAngle)
        );
        return new FixedSkyPosition(wrapDegrees(degrees(azimuth)), degrees(altitude));
    }

    private static LocalFrame observatoryFrame(Vec3 earthForward, Vec3 eastAtCentre, Vec3 orbitalNorth) {
        double cosLatitude = Math.cos(OBSERVATORY_LATITUDE);
        Vec3 up = earthForward.scale(cosLatitude * Math.cos(OBSERVATORY_LONGITUDE))
                .add(eastAtCentre.scale(cosLatitude * Math.sin(OBSERVATORY_LONGITUDE)))
                .add(orbitalNorth.scale(Math.sin(OBSERVATORY_LATITUDE))).normalize();
        Vec3 east = earthForward.scale(-Math.sin(OBSERVATORY_LONGITUDE))
                .add(eastAtCentre.scale(Math.cos(OBSERVATORY_LONGITUDE))).normalize();
        Vec3 north = up.cross(east).normalize();
        return new LocalFrame(up, east, north);
    }

    private static HorizontalPosition horizontal(Vec3 direction, LocalFrame frame) {
        double altitude = Math.asin(clamp(direction.dot(frame.up), -1.0, 1.0));
        double azimuth = Math.atan2(direction.dot(frame.east), direction.dot(frame.north));
        return new HorizontalPosition(wrapDegrees(degrees(azimuth)), degrees(altitude));
    }

    /** Position angle of the illuminated Earth limb in the renderer's local X/Z sky plane. */
    private static double earthSunPositionAngle(Vec3 sunFromEarth, HorizontalPosition earth, LocalFrame frame) {
        double azimuth = radians(earth.azimuthDegrees);
        double altitude = radians(earth.altitudeDegrees);
        Vec3 earthDirection = frame.east.scale(Math.cos(altitude) * Math.sin(azimuth))
                .add(frame.north.scale(Math.cos(altitude) * Math.cos(azimuth)))
                .add(frame.up.scale(Math.sin(altitude)));
        Vec3 screenRight = frame.east.scale(Math.cos(azimuth))
                .subtract(frame.north.scale(Math.sin(azimuth))).normalize();
        Vec3 screenDown = frame.east.scale(Math.sin(azimuth) * Math.sin(altitude))
                .add(frame.north.scale(Math.cos(azimuth) * Math.sin(altitude)))
                .subtract(frame.up.scale(Math.cos(altitude))).normalize();
        Vec3 sunTangent = sunFromEarth.subtract(earthDirection.scale(sunFromEarth.dot(earthDirection)));
        if (sunTangent.lengthSqr() < 1.0E-10D) {
            return 0.0D;
        }
        return wrapDegrees(degrees(Math.atan2(sunTangent.dot(screenDown), sunTangent.dot(screenRight))));
    }

    private static Vec3 lunarPosition(double meanAnomaly, double node, double perigeeLongitude) {
        double eccentricAnomaly = eccentricAnomaly(meanAnomaly, MOON_ECCENTRICITY);
        double trueAnomaly = 2.0 * Math.atan2(
                Math.sqrt(1.0 + MOON_ECCENTRICITY) * Math.sin(eccentricAnomaly * 0.5),
                Math.sqrt(1.0 - MOON_ECCENTRICITY) * Math.cos(eccentricAnomaly * 0.5)
        );
        double radius = MOON_SEMI_MAJOR_AXIS_KM * (1.0 - MOON_ECCENTRICITY * Math.cos(eccentricAnomaly));
        return lunarPositionFromTrueAnomaly(trueAnomaly, radius, node, perigeeLongitude);
    }

    private static Vec3 lunarPositionFromTrueAnomaly(double trueAnomaly, double radius, double node, double perigeeLongitude) {
        double argumentOfPerigee = perigeeLongitude - node;
        Vec3 inOrbitalPlane = new Vec3(
                radius * Math.cos(trueAnomaly + argumentOfPerigee),
                radius * Math.sin(trueAnomaly + argumentOfPerigee),
                0.0
        );
        return rotateZ(rotateX(inOrbitalPlane, MOON_INCLINATION), node);
    }

    private static double eccentricAnomaly(double meanAnomaly, double eccentricity) {
        double estimate = meanAnomaly;
        for (int iteration = 0; iteration < 6; iteration++) {
            estimate -= (estimate - eccentricity * Math.sin(estimate) - meanAnomaly)
                    / (1.0 - eccentricity * Math.cos(estimate));
        }
        return estimate;
    }

    private static double trueAnomaly(double meanAnomaly, double eccentricity) {
        double eccentricAnomaly = eccentricAnomaly(meanAnomaly, eccentricity);
        return 2.0 * Math.atan2(
                Math.sqrt(1.0 + eccentricity) * Math.sin(eccentricAnomaly * 0.5),
                Math.sqrt(1.0 - eccentricity) * Math.cos(eccentricAnomaly * 0.5)
        );
    }

    private static Vec3 rotateX(Vec3 vector, double radians) {
        double cosine = Math.cos(radians);
        double sine = Math.sin(radians);
        return new Vec3(vector.x, vector.y * cosine - vector.z * sine, vector.y * sine + vector.z * cosine);
    }

    private static Vec3 rotateZ(Vec3 vector, double radians) {
        double cosine = Math.cos(radians);
        double sine = Math.sin(radians);
        return new Vec3(vector.x * cosine - vector.y * sine, vector.x * sine + vector.y * cosine, vector.z);
    }

    private static double radians(double degrees) {
        return Math.toRadians(degrees);
    }

    private static double degrees(double radians) {
        return Math.toDegrees(radians);
    }

    private static double wrapRadians(double value) {
        double result = value % TAU;
        return result < 0.0 ? result + TAU : result;
    }

    private static double wrapDegrees(double value) {
        double result = value % 360.0;
        return result < 0.0 ? result + 360.0 : result;
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    public record SkyState(
            double sunAzimuthDegrees,
            double sunAltitudeDegrees,
            double earthAzimuthDegrees,
            double earthAltitudeDegrees,
            double earthIllumination,
            double earthRotationDegrees,
            double sunAngularRadiusDegrees,
            double earthAngularRadiusDegrees,
            double earthSunPositionAngleDegrees
    ) {
        public boolean isSunVisible() {
            return sunAltitudeDegrees >= -sunAngularRadiusDegrees;
        }

        public boolean isEarthVisible() {
            return earthAltitudeDegrees >= -earthAngularRadiusDegrees;
        }
    }

    public record FixedSkyPosition(double azimuthDegrees, double altitudeDegrees) {
        public boolean isVisible() {
            return altitudeDegrees >= -0.5D;
        }
    }

    private record LocalFrame(Vec3 up, Vec3 east, Vec3 north) {}

    private record HorizontalPosition(double azimuthDegrees, double altitudeDegrees) {}
}
