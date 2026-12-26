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
    public static final double AU_METRES = KILOMETERS_PER_AU * 1000;
    public static final StarSystemSnapshot SOLAR = SolarSystemCatalog.snapshot();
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
        double worldSeconds = ((double)gameTime + partialTick) * SECONDS_PER_TICK;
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
        return routeDirection(route, gameTime, partialTick, 0);
    }

    public static Vec3 routeDirection(PlanetaryTravelRoute route, long gameTime, float partialTick, double progress) {
        return routeDirection(route, gameTime, partialTick, progress, false);
    }

    public static Vec3 routeDirection(PlanetaryTravelRoute route, long gameTime, float partialTick, double progress, boolean linear) {
        return routeDirection(route, gameTime, partialTick, progress, linear, 200);
    }

    public static Vec3 routeDirection(PlanetaryTravelRoute route, long gameTime, float partialTick,
                                      double progress, boolean linear, int duration) {
        return route == null ? destinationDirection(gameTime, partialTick)
                : flight(route, ((double)gameTime + partialTick) * SECONDS_PER_TICK, progress, linear, duration).heading();
    }

    /** One block of camera movement is one metre. Only relative vectors go to the GPU. */
    public record Flight(Vec3 origin, Vec3 destination, Vec3 observer, Vec3 heading) {}

    public static Flight flight(PlanetaryTravelRoute route, double seconds, double progress) {
        return flight(route, seconds, progress, false);
    }

    public static Flight flight(PlanetaryTravelRoute route, double seconds, double progress, boolean linear) {
        return flight(route, seconds, progress, linear, 200);
    }

    /** A longer flight gets a longer horizon transition, leaving room for cruise at both ends. */
    public static double planetSpan(int duration) {
        return Math.min(0.45, Math.sqrt(72.0 / Math.max(1, duration)));
    }

    public static Flight flight(PlanetaryTravelRoute route, double seconds, double progress, boolean linear, int duration) {
        if (route.isSurfaceTransfer()) {
            Vec3 center = positionMetres(route.origin(), seconds);
            double t = Math.clamp(progress, 0.0, 1.0);
            double start = clearance(route.origin(), 8_000);
            double end = clearance(route.destination(), 2_000);
            double height = start + (end - start) * (linear ? t : ease(t));
            Vec3 heading = new Vec3(0, 1, 0);
            if (OrbitDimensions.isOrbit(route.destination().dimension())) {
                heading = levelHeading(heading, ease(Math.clamp((t - 0.75) * 4, 0.0, 1.0)));
            }
            return new Flight(center, center, center.add(0, height, 0), heading);
        }
        double t = Math.clamp(progress, 0.0, 1.0);
        Course course = course(route, seconds);
        boolean arrival = t > 0.5;
        double remaining = arrival ? 1 - t : t;
        double span = planetSpan(duration);
        if (arrival && !OrbitDimensions.isOrbit(route.destination().dimension())) {
            return course.surfaceArrival(route.destination(), remaining, span, linear);
        }
        Flight flight = course.sample(t, linear);
        if (remaining >= span) return flight;

        // Move the observer, keeping the catalog positions fixed. Interpolate the apparent
        // radius so the first few kilometres do not dominate an interplanetary crossing.
        var body = arrival ? route.destination() : route.origin();
        Vec3 center = arrival ? flight.destination() : flight.origin();
        Vec3 offset = flight.observer().subtract(center);
        double blend = ease(remaining / span);
        double radius = PlanetModel.forBody(body).radiusOr(body.radiusEarths());
        double boundary = clearance(body, arrival ? 2_000 : 8_000);
        double distance = Math.max(boundary, offset.length());
        if (radius > 0) {
            double near = Math.asin(radius / boundary);
            double far = Math.asin(radius / distance);
            distance = radius / Math.sin(near + (far - near) * blend);
        }

        // Leave vertically and roll into the course, or level out for a station.
        double angle = blend * Math.PI / 2;
        double sin = Math.sin(angle), cos = Math.cos(angle);
        Vec3 radial = offset.normalize().scale(sin).add(0, cos, 0).normalize();
        Vec3 heading = arrival
                ? levelHeading(flight.heading(), 1 - blend)
                : flight.heading().scale(sin).add(0, cos, 0).normalize();
        return new Flight(flight.origin(), flight.destination(), center.add(radial.scale(distance)), heading);
    }

    private static Vec3 levelHeading(Vec3 heading, double blend) {
        // A local ascent has no horizontal bearing. Use the station's positive Z axis.
        Vec3 horizontal = heading.horizontalDistanceSqr() < 1.0e-12
                ? new Vec3(0, 0, 1) : new Vec3(heading.x, 0, heading.z).normalize();
        return heading.lerp(horizontal, blend).normalize();
    }

    private static double ease(double t) {
        return t*t*t*(10 + t*(6*t - 15));
    }

    public static double distanceMetres(PlanetaryTravelRoute route, double seconds) {
        if (route.isSurfaceTransfer()) {
            return Math.abs(clearance(route.origin(), 8_000) - clearance(route.destination(), 2_000));
        }
        return course(route, seconds).length();
    }

    public static Vec3 positionMetres(PlanetaryTravelRoute.Body body, double seconds) {
        return heliocentricPosition(body, seconds).scale(AU_METRES);
    }

    private static double clearance(PlanetaryTravelRoute.Body body, double surfaceHeight) {
        return PlanetModel.forBody(body).radiusOr(body.radiusEarths())
                + (OrbitDimensions.isOrbit(body.dimension()) ? OrbitDimensions.ALTITUDE_METRES : surfaceHeight);
    }

    private static Course course(PlanetaryTravelRoute route, double seconds) {
        Vec3 from = positionMetres(route.origin(), seconds);
        Vec3 to = positionMetres(route.destination(), seconds);
        var path = SolarRoutePath.create(from, to, Vec3.ZERO, ORBITAL_BASIS_U, ORBITAL_BASIS_V,
                PlanetModel.SUN.radius * 1.05);
        double start = clearance(route.origin(), 8_000);
        double end = clearance(route.destination(), 2_000);
        return new Course(from, to, path, start, Math.max(0, path.length() - start - end));
    }

    private record Course(Vec3 from, Vec3 to, SolarRoutePath path, double start, double length) {
        Flight surfaceArrival(PlanetaryTravelRoute.Body body, double remaining, double span, boolean linear) {
            // Stay on the solar detour until the last straight leg.
            double boundary = clearance(body, 2_000);
            if (path.tangentEnd != null && length > 0) {
                span = Math.min(span, (path.lastLength - boundary) / length);
            }
            if (remaining >= span || length == 0) return sample(1 - remaining, linear);

            // Aim at the centre throughout entry. Grow the apparent disc right through
            // the handoff instead of easing to a stop above the destination's pole.
            Flight entry = sample(1 - span, linear);
            Vec3 inward = to.subtract(entry.observer());
            double radius = PlanetModel.forBody(body).radiusOr(body.radiusEarths());
            double startDistance = Math.max(boundary, inward.length());
            double t = 1 - remaining / span;
            double distance;
            if (radius > 0) {
                double far = Math.asin(radius / startDistance);
                double near = Math.asin(radius / boundary);
                // Match the incoming angular speed where possible, without overshooting.
                double slope = linear ? 1 : 30 * span * span * (1 - span) * (1 - span);
                double angularSpeed = Math.tan(far) * length * span * slope / startDistance;
                double growth = (near - far) * t * t + Math.min(angularSpeed, near - far) * t * (1 - t);
                distance = radius / Math.sin(far + growth);
            } else {
                distance = startDistance + (boundary - startDistance) * t;
            }
            Vec3 heading = inward.normalize();
            return new Flight(from, to, to.subtract(heading.scale(distance)), heading);
        }

        Flight sample(double progress, boolean linear) {
            if (length == 0) return new Flight(from, to, from.add(0, start, 0), DESTINATION_DIRECTION);
            double t = Math.clamp(progress, 0.0, 1.0);
            double distance = start + length * (linear ? t : ease(t));
            double u = distance / path.length();
            Vec3 heading = path.tangentStart == null ? to.subtract(from).normalize()
                    : path.position(u + 1e-9).subtract(path.position(u - 1e-9)).normalize();
            return new Flight(from, to, path.position(u), heading);
        }
    }

    public static Vec3 orbitMetres(double au, double speed, double phase, double seconds) {
        return orbitalPosition(au, speed, phase, seconds).scale(AU_METRES);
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
        if (body.parent() != null) {
            return heliocentricPosition(body.parent(), elapsedSeconds).add(orbitalPosition(
                    body.orbitalDistanceAu(), body.orbitalSpeedKmPerSecond(), body.orbitalPhaseRadians(), elapsedSeconds));
        }
        // Legacy routes lacked a parent and could only target Earth's Moon.
        if (body.kind() == PlanetaryTravelRoute.Kind.MOON) {
            PlanetSnapshot earth = SOLAR.planets().get(SolarSystemCatalog.EARTH_INDEX);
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

    /**
     * A shortest path in the orbital plane which treats the Sun as an
     * obstacle.  A clear route remains a straight chord; a route that would
     * cut through the Sun is replaced with two tangent segments and the
     * shorter arc along the solar surface.
     */
    private static final class SolarRoutePath {
        private static final double FULL_TURN = Math.PI * 2.0D;

        private final Vec3 start;
        private final Vec3 tangentStart;
        private final Vec3 tangentEnd;
        private final Vec3 end;
        private final Vec3 sunCenter;
        private final Vec3 basisU;
        private final Vec3 basisV;
        private final double firstLength;
        private final double arcLength;
        private final double lastLength;
        private final double totalLength;
        private final double arcStartAngle;
        private final double arcDirection;
        private final double radius;

        private SolarRoutePath(
                Vec3 start,
                Vec3 tangentStart,
                Vec3 tangentEnd,
                Vec3 end,
                Vec3 sunCenter,
                Vec3 basisU,
                Vec3 basisV,
                double firstLength,
                double arcLength,
                double lastLength,
                double arcStartAngle,
                double arcDirection,
                double radius
        ) {
            this.start = start;
            this.tangentStart = tangentStart;
            this.tangentEnd = tangentEnd;
            this.end = end;
            this.sunCenter = sunCenter;
            this.basisU = basisU;
            this.basisV = basisV;
            this.firstLength = firstLength;
            this.arcLength = arcLength;
            this.lastLength = lastLength;
            this.totalLength = firstLength + arcLength + lastLength;
            this.arcStartAngle = arcStartAngle;
            this.arcDirection = arcDirection;
            this.radius = radius;
        }

        private static SolarRoutePath create(
                Vec3 start,
                Vec3 end,
                Vec3 sunCenter,
                Vec3 basisU,
                Vec3 basisV,
                double radius
        ) {
            Vec3 startRelative = start.subtract(sunCenter);
            Vec3 endRelative = end.subtract(sunCenter);
            double startX = startRelative.dot(basisU);
            double startY = startRelative.dot(basisV);
            double endX = endRelative.dot(basisU);
            double endY = endRelative.dot(basisV);
            double startDistance = Math.hypot(startX, startY);
            double endDistance = Math.hypot(endX, endY);
            if (radius <= 0.0D || startDistance <= radius || endDistance <= radius
                    || !segmentIntersectsSun(startX, startY, endX, endY, radius)) {
                return direct(start, end, sunCenter, basisU, basisV, radius);
            }

            Vec3[] startTangents = tangentPoints(startX, startY, startDistance, radius, sunCenter, basisU, basisV);
            Vec3[] endTangents = tangentPoints(endX, endY, endDistance, radius, sunCenter, basisU, basisV);
            SolarRoutePath best = null;
            for (Vec3 candidateStart : startTangents) {
                for (Vec3 candidateEnd : endTangents) {
                    double startAngle = Math.atan2(
                            candidateStart.subtract(sunCenter).dot(basisV),
                            candidateStart.subtract(sunCenter).dot(basisU)
                    );
                    double endAngle = Math.atan2(
                            candidateEnd.subtract(sunCenter).dot(basisV),
                            candidateEnd.subtract(sunCenter).dot(basisU)
                    );
                    double counterClockwise = positiveAngle(endAngle - startAngle);
                    for (double direction : new double[]{1.0D, -1.0D}) {
                        double arcAngle = direction > 0.0D
                                ? counterClockwise
                                : FULL_TURN - counterClockwise;
                        double firstLength = start.distanceTo(candidateStart);
                        double arcLength = radius * arcAngle;
                        double lastLength = candidateEnd.distanceTo(end);
                        SolarRoutePath candidate = new SolarRoutePath(
                                start,
                                candidateStart,
                                candidateEnd,
                                end,
                                sunCenter,
                                basisU,
                                basisV,
                                firstLength,
                                arcLength,
                                lastLength,
                                startAngle,
                                direction,
                                radius
                        );
                        if (best == null || candidate.totalLength < best.totalLength) {
                            best = candidate;
                        }
                    }
                }
            }
            return best == null ? direct(start, end, sunCenter, basisU, basisV, radius) : best;
        }

        private static SolarRoutePath direct(
                Vec3 start,
                Vec3 end,
                Vec3 sunCenter,
                Vec3 basisU,
                Vec3 basisV,
                double radius
        ) {
            return new SolarRoutePath(
                    start,
                    null,
                    null,
                    end,
                    sunCenter,
                    basisU,
                    basisV,
                    start.distanceTo(end),
                    0.0D,
                    0.0D,
                    0.0D,
                    0.0D,
                    radius
            );
        }

        private static boolean segmentIntersectsSun(double startX, double startY, double endX, double endY, double radius) {
            double dx = endX - startX;
            double dy = endY - startY;
            double lengthSquared = dx * dx + dy * dy;
            if (lengthSquared <= 1.0E-12D) {
                return Math.hypot(startX, startY) <= radius;
            }
            double amount = Math.clamp(-(startX * dx + startY * dy) / lengthSquared, 0.0D, 1.0D);
            double closestX = startX + dx * amount;
            double closestY = startY + dy * amount;
            return Math.hypot(closestX, closestY) < radius;
        }

        private static Vec3[] tangentPoints(
                double x,
                double y,
                double distance,
                double radius,
                Vec3 center,
                Vec3 basisU,
                Vec3 basisV
        ) {
            double distanceSquared = distance * distance;
            double radialScale = radius * radius / distanceSquared;
            double tangentScale = radius * Math.sqrt(Math.max(0.0D, distanceSquared - radius * radius))
                    / distanceSquared;
            double tangentX = -y;
            double tangentY = x;
            return new Vec3[]{
                    center.add(basisU.scale(radialScale * x + tangentScale * tangentX))
                            .add(basisV.scale(radialScale * y + tangentScale * tangentY)),
                    center.add(basisU.scale(radialScale * x - tangentScale * tangentX))
                            .add(basisV.scale(radialScale * y - tangentScale * tangentY))
            };
        }

        private static double positiveAngle(double angle) {
            double normalized = angle % FULL_TURN;
            return normalized < 0.0D ? normalized + FULL_TURN : normalized;
        }

        private double length() {
            return totalLength;
        }

        private Vec3 position(double progress) {
            double distance = Math.clamp(progress, 0.0D, 1.0D) * totalLength;
            if (tangentStart == null || distance <= firstLength) {
                double amount = firstLength <= 1.0E-9D ? 1.0D : distance / firstLength;
                return interpolate(start, tangentStart == null ? end : tangentStart, amount);
            }
            distance -= firstLength;
            if (distance <= arcLength) {
                double angle = arcStartAngle + arcDirection * distance / Math.max(1.0E-9D, radius);
                return sunCenter
                        .add(basisU.scale(Math.cos(angle) * radius))
                        .add(basisV.scale(Math.sin(angle) * radius));
            }
            distance -= arcLength;
            double amount = lastLength <= 1.0E-9D ? 1.0D : distance / lastLength;
            return interpolate(tangentEnd, end, amount);
        }

        private static Vec3 interpolate(Vec3 start, Vec3 end, double amount) {
            double t = Math.clamp(amount, 0.0D, 1.0D);
            return new Vec3(
                    start.x + (end.x - start.x) * t,
                    start.y + (end.y - start.y) * t,
                    start.z + (end.z - start.z) * t
            );
        }
    }
}
