package dev.oriontech.neoforge.laser;

/** Operations used by integrated facilities when consuming stored hatch power. */
public interface StoredHatchPower {
    long storedEnergy();
    long capacity();
    boolean consumeEnergy(long amount, boolean simulate);
    boolean canSupplyRoom();
    boolean consumeForRoom(long amount, boolean simulate);
    void setRoomSupply(boolean enabled);
}
