package dev.kmutliblock.block;

import net.minecraft.util.StringRepresentable;

public enum MachinePartSkin implements StringRepresentable {
    NONE("none");

    private final String serializedName;

    MachinePartSkin(String serializedName) {
        this.serializedName = serializedName;
    }

    @Override
    public String getSerializedName() {
        return this.serializedName;
    }
}
