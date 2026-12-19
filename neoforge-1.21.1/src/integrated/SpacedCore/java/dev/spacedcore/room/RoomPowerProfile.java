package dev.spacedcore.room;

/** Energy and room-condition behavior shared by room types. */
public record RoomPowerProfile(
        long cleaningEnergyPerTick,
        long maintenanceEnergyPerTick,
        int cleaningCycleTicks,
        int baseCleaningGain,
        long baseRoomVolume,
        int unpoweredDecayPerTick,
        int maximumLevel
) {
    public static final int DEFAULT_MAX_LEVEL = 10_000;
    /** Kept as a source-compatible alias for existing cleanroom integrations. */
    @Deprecated
    public static final int MAX_CLEANLINESS = DEFAULT_MAX_LEVEL;

    public RoomPowerProfile(
            long cleaningEnergyPerTick,
            long maintenanceEnergyPerTick,
            int cleaningCycleTicks,
            int baseCleaningGain,
            long baseRoomVolume,
            int unpoweredDecayPerTick
    ) {
        this(
                cleaningEnergyPerTick,
                maintenanceEnergyPerTick,
                cleaningCycleTicks,
                baseCleaningGain,
                baseRoomVolume,
                unpoweredDecayPerTick,
                DEFAULT_MAX_LEVEL
        );
    }

    public RoomPowerProfile {
        if (cleaningEnergyPerTick < 0L || maintenanceEnergyPerTick < 0L
                || cleaningCycleTicks < 1 || baseCleaningGain < 1
                || baseRoomVolume < 1L || unpoweredDecayPerTick < 1 || maximumLevel < 1) {
            throw new IllegalArgumentException("Invalid room power profile");
        }
    }

    /** A room receives the configured gain scaled by its volume. */
    public int cleaningGain(RoomBounds bounds) {
        long volume = Math.max(1L, bounds.totalVolume());
        long scaled = (long) this.baseCleaningGain * this.baseRoomVolume / volume;
        return (int) Math.max(1L, Math.min(Integer.MAX_VALUE, scaled));
    }
}
