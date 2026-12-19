package dev.spacedcore.block;

import net.minecraft.util.StringRepresentable;

/** Simple two-state side mode used by temporary fluid infrastructure blocks. */
public enum FluidSideMode implements StringRepresentable {
    INPUT("input"),
    OUTPUT("output");

    private final String serializedName;

    FluidSideMode(String serializedName) {
        this.serializedName = serializedName;
    }

    public FluidSideMode toggle() {
        return this == INPUT ? OUTPUT : INPUT;
    }

    @Override
    public String getSerializedName() {
        return this.serializedName;
    }
}
