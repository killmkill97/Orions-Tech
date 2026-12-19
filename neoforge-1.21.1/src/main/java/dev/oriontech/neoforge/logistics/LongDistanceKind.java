package dev.oriontech.neoforge.logistics;

public enum LongDistanceKind {
    ITEM("item"), FLUID("fluid"), INTEGRATED("integrated");

    final String id;
    LongDistanceKind(String id) { this.id = id; }
    public boolean items() { return this != FLUID; }
    public boolean fluids() { return this != ITEM; }
}
