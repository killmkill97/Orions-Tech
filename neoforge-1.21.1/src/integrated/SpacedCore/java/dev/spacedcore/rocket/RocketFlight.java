package dev.spacedcore.rocket;

/** Tick-based vertical flight; one fuel unit is half a millibucket. */
public final class RocketFlight {
    public static final int BLOCKS_PER_ENGINE = 15;
    public static final int TANK_CAPACITY = 16_000;
    public static final int LOADER_CAPACITY = 64_000;
    /** Fuel is stored internally as half-millibucket units: 2,000 units equal 1 bucket. */
    public static final long FUEL_UNITS_PER_WEIGHT_BLOCK = 2_000L;
    public static final double TARGET_Y = 2000.0;
    public static final double GRAVITY = 0.04;
    public static final double THRUST = 0.12;
    public static final double NET_ACCELERATION = THRUST - GRAVITY;
    private static final double LANDING_ACCELERATION = NET_ACCELERATION * 0.5;
    private static final double LOG_EASE_SHARPNESS = 99.0;

    public enum Phase { READY, ASCENDING, COASTING, BRAKING, LANDED }

    public record Step(double velocity, long fuelUnits, Phase phase, boolean burning) {}

    private RocketFlight() {}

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
        return blocks > 0 && engines > 0 && blocks <= (long) engines * BLOCKS_PER_ENGINE;
    }

    /** Returns the whole-block weight contributed by the current fuel load. */
    public static int fuelWeightBlocks(long fuelUnits) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, fuelUnits) / FUEL_UNITS_PER_WEIGHT_BLOCK);
    }

    /** Combines the structural block count with the fuel's one-block-per-bucket weight. */
    public static int totalWeightBlocks(int blocks, long fuelUnits) {
        long structuralBlocks = Math.max(0, blocks);
        return (int) Math.min(Integer.MAX_VALUE, structuralBlocks + fuelWeightBlocks(fuelUnits));
    }

    public static boolean canLift(int blocks, int engines, long fuelUnits) {
        return canLift(totalWeightBlocks(blocks, fuelUnits), engines);
    }

    /**
     * Returns the maximum powered flight time for the current structural and
     * fuel load.  Fuel consumption is the same one-unit-per-weight-block rule
     * used by {@link #step}; the calculation also accounts for the fuel weight
     * dropping by one block for every bucket that is burned.
     */
    public static double maximumFlightSeconds(int structuralBlocks, int engines, long fuelUnits) {
        long fuel = Math.max(0L, fuelUnits);
        if (fuel <= 0L || !canLift(structuralBlocks, engines, fuel)) {
            return 0.0D;
        }

        long ticks = 0L;
        int safety = 0;
        while (fuel > 0L && safety++ < 1_000_000) {
            int weight = totalWeightBlocks(structuralBlocks, fuel);
            if (weight <= 0) {
                break;
            }
            long fuelBucketStart = (long) fuelWeightBlocks(fuel) * FUEL_UNITS_PER_WEIGHT_BLOCK;
            long unitsUntilWeightDrop = fuel - fuelBucketStart + 1L;
            long ticksUntilEmpty = (fuel + weight - 1L) / weight;
            long ticksUntilDrop = (unitsUntilWeightDrop + weight - 1L) / weight;
            long stepTicks = Math.max(1L, Math.min(ticksUntilEmpty, ticksUntilDrop));
            ticks += stepTicks;
            long consumed = stepTicks >= (fuel + weight - 1L) / weight
                    ? fuel
                    : stepTicks * (long) weight;
            fuel -= consumed;
        }
        return ticks / 20.0D;
    }

    public static Step step(double y, double velocity, double groundY, int blocks, long fuelUnits, Phase phase) {
        if (phase == Phase.READY || phase == Phase.LANDED) {
            return new Step(0, fuelUnits, phase, false);
        }
        if (phase == Phase.ASCENDING && (y >= TARGET_Y || fuelUnits <= 0)) {
            phase = Phase.COASTING;
        }
        double distance = Math.max(0, y - groundY);
        if (phase == Phase.COASTING && velocity < 0
                && distance <= velocity * velocity / (2 * LANDING_ACCELERATION) + Math.abs(velocity) * 3 + 2) {
            phase = Phase.BRAKING;
        }
        double thrust = 0;
        if (phase == Phase.ASCENDING) {
            double ascentProgress = Math.clamp(
                    distance / Math.max(1.0D, TARGET_Y - groundY), 0.0D, 1.0D
            );
            // Keep enough thrust to lift on the first tick, then ramp up on a
            // logarithmic curve instead of applying the full force instantly.
            thrust = THRUST * (0.4D + 0.6D * logarithmicEaseIn(ascentProgress));
        } else if (phase == Phase.BRAKING) {
            // Reserve thrust headroom for discrete ticks and changes in terrain height.
            double desired = -Math.max(0.05, Math.sqrt(2 * LANDING_ACCELERATION * Math.max(0, distance - 0.75)));
            double approach = Math.clamp(1.0D - distance
                    / Math.max(1.0D, Math.abs(velocity) * 6.0D + 30.0D), 0.0D, 1.0D);
            double easing = 0.35D + 0.65D * logarithmicEaseIn(approach);
            thrust = Math.clamp(desired - (velocity - GRAVITY), 0, THRUST) * easing;
        }
        boolean burning = thrust > 0 && fuelUnits > 0 && blocks > 0;
        if (burning) {
            long used = Math.min(fuelUnits, blocks);
            thrust *= (double) used / blocks;
            fuelUnits -= used;
        } else {
            thrust = 0;
        }
        return new Step(velocity - GRAVITY + thrust, fuelUnits, phase, burning);
    }
}
