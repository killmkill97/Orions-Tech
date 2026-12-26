package dev.spacedcore.rocket;

/** The tank counts engine-ticks so short burns and saves never round away part of a millibucket. */
public final class IonDrive {
    public static final int TICKS_PER_MB = 200;
    public static final int FE_PER_TICK = 32;
    public static final int SPEED_DIVISOR = 4;
    public static final int LIFT_DIVISOR = 4;
    private static final long UNITS_PER_BLOCK = 10_000L * TICKS_PER_MB;
    private static final long SCALE = RocketGravity.EARTH;
    private static final long SCALED_MB = TICKS_PER_MB * SCALE;
    private long scaledUnits;

    public static int liftLimit(int engines) {
        return RocketGravity.liftLimit(engines, true, RocketGravity.EARTH);
    }

    public static long travelTime(long ticks) {
        return Math.min(Long.MAX_VALUE / SPEED_DIVISOR, Math.max(1, ticks)) * SPEED_DIVISOR;
    }

    public long units() { return Math.ceilDiv(scaledUnits, SCALE); }
    int fraction() { return (int) (units() * SCALE - scaledUnits); }
    int weight() { return (int) (scaledUnits / (UNITS_PER_BLOCK * SCALE)); }

    void restore(long saved, int fraction, int capacity) {
        long units = Math.clamp(saved, 0L, (long) capacity * TICKS_PER_MB);
        scaledUnits = Math.max(0, units * SCALE - fraction);
    }

    int fill(int amount, int capacity) {
        int accepted = (int) Math.min(amount, capacity - Math.ceilDiv(scaledUnits, SCALED_MB));
        scaledUnits += accepted * SCALED_MB;
        return accepted;
    }

    int drain(int amount) {
        int drained = (int) Math.min(amount, scaledUnits / SCALED_MB);
        scaledUnits -= drained * SCALED_MB;
        return drained;
    }

    boolean hasFuel(int engines, int gravity) {
        return scaledUnits >= (long) engines * gravity;
    }

    long remainingTicks(int engines, long energy, boolean infiniteFuel, int gravity) {
        if (engines <= 0) return 0;
        long powered = energy / (engines * FE_PER_TICK);
        return infiniteFuel ? powered : Math.min(powered, scaledUnits / ((long) engines * gravity));
    }

    void burn(int engines, RocketFreight cells, boolean infiniteFuel, int gravity) {
        if (remainingTicks(engines, cells.energy(), infiniteFuel, gravity) == 0) {
            throw new IllegalStateException("Ion drive cannot burn without power and propellant");
        }
        cells.consumeDriveEnergy((long) engines * FE_PER_TICK);
        if (!infiniteFuel) scaledUnits -= (long) engines * gravity;
    }
}
