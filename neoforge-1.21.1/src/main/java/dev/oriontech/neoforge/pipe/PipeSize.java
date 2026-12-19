package dev.oriontech.neoforge.pipe;

public enum PipeSize {
    SMALL("small", 1, 4), MEDIUM("medium", 3, 8), LARGE("large", 6, 12);
    public final String id;
    public final int multiplier;
    public final int pixels;
    PipeSize(String id, int multiplier, int pixels) {
        this.id = id; this.multiplier = multiplier; this.pixels = pixels;
    }
}
