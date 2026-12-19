package dev.oriontech.neoforge.substation.block.entity;

import java.util.Arrays;

/** FE transferred in the current game tick and the preceding 19 ticks. */
final class EnergyFlowMeter {
    private final long[] samples = new long[20];
    private long lastTick = Long.MIN_VALUE;
    private long total;
    private int slot;

    void record(long tick, long amount) {
        if (amount == 0) return;
        advance(tick);
        samples[slot] += amount;
        total += amount;
    }

    long previous(long tick) {
        advance(tick);
        return samples[(slot+samples.length-1)%samples.length];
    }

    long read(long tick) {
        advance(tick);
        return total;
    }

    private void advance(long tick) {
        if (tick == lastTick) return;
        if (lastTick == Long.MIN_VALUE || tick < lastTick || tick - lastTick >= samples.length) {
            Arrays.fill(samples, 0);
            total = 0;
            slot = 0;
        } else {
            for (long elapsed = tick - lastTick; elapsed > 0; elapsed--) {
                slot = (slot + 1) % samples.length;
                total -= samples[slot];
                samples[slot] = 0;
            }
        }
        lastTick = tick;
    }
}
