package dev.kmutliblock.multiblock;

import dev.kmutliblock.voltage.NFVoltageTier;

public record VoltageTierRange(NFVoltageTier min, NFVoltageTier max) {
    public VoltageTierRange {
        if (min.ordinal() > max.ordinal()) {
            NFVoltageTier originalMin = min;
            min = max;
            max = originalMin;
        }
    }

    public boolean contains(NFVoltageTier tier) {
        return tier.ordinal() >= this.min.ordinal() && tier.ordinal() <= this.max.ordinal();
    }
}
