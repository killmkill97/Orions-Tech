package dev.oriontech.neoforge.superstorage;

/** Capacities use mB for fluids and individual items for chests. */
public enum SuperStorageTier {
    LV(1_024_000, 4_096),
    MV(4_096_000, 16_384),
    HV(16_384_000, 65_536),
    EV(65_536_000, 262_144),
    IV(262_144_000, 1_048_576);

    private final int fluidCapacity;
    private final int itemCapacity;

    SuperStorageTier(int fluidCapacity, int itemCapacity) {
        this.fluidCapacity = fluidCapacity;
        this.itemCapacity = itemCapacity;
    }

    public String id() { return name().toLowerCase(java.util.Locale.ROOT); }
    public int fluidCapacity() { return fluidCapacity; }
    public int itemCapacity() { return itemCapacity; }
}
