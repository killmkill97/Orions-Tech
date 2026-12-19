package dev.kmutliblock.multiblock;

import java.util.Locale;

public enum PartRole {
    ITEM_INPUT("item_input"),
    ITEM_OUTPUT("item_output"),
    FLUID_INPUT("fluid_input"),
    FLUID_OUTPUT("fluid_output"),
    ENERGY_INPUT("energy_input"),
    ENERGY_OUTPUT("energy_output"),
    PARALLEL_HATCH("parallel_hatch"),
    CONFIGURATION("configuration");

    private final String id;

    PartRole(String id) {
        this.id = id;
    }

    public String id() {
        return this.id;
    }

    public static PartRole byId(String id) {
        String normalized = id.trim().toLowerCase(Locale.ROOT);
        for (PartRole role : values()) {
            if (role.id.equals(normalized)) {
                return role;
            }
        }
        throw new IllegalArgumentException("Unknown multiblock part role: " + id);
    }
}
