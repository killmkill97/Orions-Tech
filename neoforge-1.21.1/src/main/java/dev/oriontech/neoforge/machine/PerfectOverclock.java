package dev.oriontech.neoforge.machine;

/** Each voltage step multiplies both throughput and FE/t by four. */
public final class PerfectOverclock {
    public static int factor(int minimumTier, int selectedTier) {
        if (minimumTier < 0 || selectedTier < minimumTier || selectedTier > PowerTier.LUV.ordinal())
            throw new IllegalArgumentException("Unsupported overclock tier " + selectedTier);
        return 1 << (2 * (selectedTier - minimumTier));
    }

    public static long power(long basePower, int minimumTier, int selectedTier) {
        return Math.multiplyExact(basePower, factor(minimumTier, selectedTier));
    }

    public static int duration(int baseTicks, int minimumTier, int selectedTier) {
        return Math.max(1, Math.ceilDiv(baseTicks, factor(minimumTier, selectedTier)));
    }

    private PerfectOverclock() {}
}
