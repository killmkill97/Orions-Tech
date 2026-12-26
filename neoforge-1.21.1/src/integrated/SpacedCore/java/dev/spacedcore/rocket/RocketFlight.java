package dev.spacedcore.rocket;

/** Vertical motion treats available fuel and the cost of one burn in the same units. */
public final class RocketFlight {
    public static final int BLOCKS_PER_ENGINE = 30;
    public static final int TANK_CAPACITY = 16_000;
    public static final int LOADER_CAPACITY = 64_000;
    /** Fuel is stored internally as half-millibucket units: 2,000 units equal 1 bucket. */
    public static final long FUEL_UNITS_PER_WEIGHT_BLOCK = 2_000L;
    public static final double TARGET_Y = 2000.0;
    public static final int ASCENT_TICKS = 20 * 20;
    public static final double GRAVITY = 0.04;
    public static final double THRUST = 0.12;
    public static final double NET_ACCELERATION = THRUST - GRAVITY;
    private static final double LANDING_ACCELERATION = NET_ACCELERATION * 0.5;
    private static final double LOG_EASE_SHARPNESS = 99.0;

    public enum Phase { READY, ASCENDING, COASTING, BRAKING, LANDED }

    public record Step(double velocity, long fuelUnits, Phase phase, boolean burning) {}

    private RocketFlight() {}

    /** All launch modes ease away from the pad and level off before cruise or descent. */
    static double ascentY(double start, double target, int ticks) {
        if (ticks >= ASCENT_TICKS) return target;
        double t = ticks / (double) ASCENT_TICKS;
        return start + (target - start) * t * t * (3 - 2 * t);
    }

    /** Recover the closest preceding tick for rockets saved before the shared launch clock. */
    static int resumeAscent(double start, double target, double current) {
        int low = 0, high = ASCENT_TICKS;
        while (low + 1 < high) {
            int mid = (low + high) / 2;
            if (ascentY(start, target, mid) <= current) low = mid;
            else high = mid;
        }
        return low;
    }

    /** Logarithmic ease-in: starts gently and approaches full movement near the end. */
    public static double logarithmicEaseIn(double progress) {
        double p = Math.clamp(progress, 0.0D, 1.0D);
        return 1.0D - Math.log1p(LOG_EASE_SHARPNESS * (1.0D - p))
                / Math.log1p(LOG_EASE_SHARPNESS);
    }

    /** Logarithmic ease-out: retains speed early and eases toward a soft stop. */
    public static double logarithmicEaseOut(double progress) {
        double p = Math.clamp(progress, 0.0D, 1.0D);
        return Math.log1p(LOG_EASE_SHARPNESS * p) / Math.log1p(LOG_EASE_SHARPNESS);
    }

    public static boolean canLift(int blocks, int engines) {
        return blocks > 0 && blocks <= RocketGravity.liftLimit(engines, false, RocketGravity.EARTH);
    }

    // Fuel and oxidizer use half and quarter millibuckets respectively.
    private static final long QUARTERS_PER_BLOCK = 2 * FUEL_UNITS_PER_WEIGHT_BLOCK * RocketGravity.EARTH;

    public static int propellantWeightBlocks(long fuelUnits, int oxidizerUnits) {
        return propellantWeightBlocks(fuelUnits, oxidizerUnits, 0);
    }

    static int propellantWeightBlocks(long fuelUnits, int oxidizerUnits, int fraction) {
        long fuel = Math.max(0, fuelUnits * RocketGravity.EARTH - fraction);
        long oxygen = Math.max(0, (long) oxidizerUnits * RocketGravity.EARTH - fraction);
        return (int) ((2 * fuel + oxygen) / QUARTERS_PER_BLOCK);
    }

    public static double maximumFlightSeconds(int structuralBlocks, int engines, long fuelUnits, int oxidizerUnits) {
        return maximumFlightSeconds(structuralBlocks, RocketGravity.liftLimit(engines, false, RocketGravity.EARTH),
                fuelUnits, oxidizerUnits, 0, RocketGravity.EARTH);
    }

    /** Skip runs of identical weight. Each burn removes two fuel quarters and one oxygen quarter per unit. */
    static double maximumFlightSeconds(int structuralBlocks, int liftLimit, long fuelUnits, int oxidizerUnits,
                                       int fraction, int gravity) {
        long available = Math.min(fuelUnits, oxidizerUnits) * RocketGravity.EARTH - fraction;
        if (available <= 0 || structuralBlocks <= 0) return 0;
        long quarters = (2 * fuelUnits + oxidizerUnits) * RocketGravity.EARTH - 3L * fraction;
        if (structuralBlocks + quarters / QUARTERS_PER_BLOCK > liftLimit) return 0;
        long ticks = 0;
        while (available > 0) {
            long cost = (structuralBlocks + quarters / QUARTERS_PER_BLOCK) * gravity;
            long untilDrop = (quarters % QUARTERS_PER_BLOCK) / (3 * cost) + 1;
            long batch = Math.min(untilDrop, Math.ceilDiv(available, cost));
            ticks += batch;
            long burned = Math.min(available, batch * cost);
            available -= burned;
            quarters -= 3 * burned;
        }
        return ticks / 20.0D;
    }

    static Step step(double y, double velocity, double groundY, long burnCost, long fuelUnits, Phase phase,
                     double launchY, int ascentTicks) {
        if (phase == Phase.READY || phase == Phase.LANDED) {
            return new Step(0, fuelUnits, phase, false);
        }
        if (phase == Phase.ASCENDING) {
            if (y < TARGET_Y && fuelUnits > 0 && burnCost > 0) {
                double nextY = ascentY(launchY, TARGET_Y, ascentTicks);
                return new Step(nextY - y, Math.max(0L, fuelUnits - burnCost), phase, true);
            }
            phase = Phase.COASTING;
        }
        double distance = Math.max(0, y - groundY);
        if (phase == Phase.COASTING && velocity < 0
                && distance <= velocity * velocity / (2 * LANDING_ACCELERATION) + Math.abs(velocity) * 3 + 2) {
            phase = Phase.BRAKING;
        }
        double thrust = 0;
        if (phase == Phase.BRAKING) {
            // Reserve thrust headroom for discrete ticks and changes in terrain height.
            double desired = -Math.max(0.05, Math.sqrt(2 * LANDING_ACCELERATION * Math.max(0, distance - 0.75)));
            double approach = Math.clamp(1.0D - distance
                    / Math.max(1.0D, Math.abs(velocity) * 6.0D + 30.0D), 0.0D, 1.0D);
            double easing = 0.35D + 0.65D * logarithmicEaseIn(approach);
            thrust = Math.clamp(desired - (velocity - GRAVITY), 0, THRUST) * easing;
        }
        boolean burning = thrust > 0 && fuelUnits > 0 && burnCost > 0;
        if (burning) {
            long used = Math.min(fuelUnits, burnCost);
            thrust *= (double) used / burnCost;
            fuelUnits -= used;
        } else {
            thrust = 0;
        }
        return new Step(velocity - GRAVITY + thrust, fuelUnits, phase, burning);
    }
}
