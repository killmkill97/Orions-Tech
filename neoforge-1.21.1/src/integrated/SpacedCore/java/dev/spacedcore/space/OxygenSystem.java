package dev.spacedcore.space;

/** Shared saturation cadence used by space bases and pressurized rockets. */
public final class OxygenSystem {
    public static final int MAX_SATURATION = 200;
    public static final int OXYGEN_MB_PER_SATURATION = 10;
    public static final int TICKS_PER_SATURATION_USE = 20;

    private OxygenSystem() {
    }

    /**
     * Applies one environment tick.  Saturation falls once per second and is
     * immediately refilled one point at a time while the source has oxygen.
     */
    public static TickResult tick(
            int saturation,
            int ticksUntilDrain,
            int maximum,
            OxygenSource source
    ) {
        int nextSaturation = Math.max(0, Math.min(maximum, saturation));
        int nextTicks = ticksUntilDrain - 1;
        if (nextTicks <= 0) {
            nextTicks = TICKS_PER_SATURATION_USE - 1;
            nextSaturation = Math.max(0, nextSaturation - 1);
        }
        if (nextSaturation < maximum && consume(source, OXYGEN_MB_PER_SATURATION)) {
            nextSaturation++;
        }
        return new TickResult(nextSaturation, nextTicks, nextSaturation > 0);
    }

    /** Atomically draws oxygen only when the source can provide the full amount. */
    public static boolean consume(OxygenSource source, int amount) {
        return amount > 0
                && source.available() >= amount
                && source.drain(amount) >= amount;
    }

    @FunctionalInterface
    public interface OxygenSource {
        int available();

        default int drain(int amount) {
            return 0;
        }
    }

    public record TickResult(int saturation, int ticksUntilDrain, boolean ready) {
    }
}
