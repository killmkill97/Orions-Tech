package dev.kmutliblock.multiblock;

import java.util.Locale;

public enum PartRole {
    ITEM_INPUT("item_input"),
    ITEM_OUTPUT("item_output"),
    FLUID_INPUT("fluid_input"),
    FLUID_OUTPUT("fluid_output"),
    ENERGY_INPUT("energy_input"),
    ENERGY_OUTPUT("energy_output"),
    HEAT("heat_hatch"),
    PRESSURE_INPUT("pressure_input"),
    PRESSURE_OUTPUT("pressure_output"),
    PARALLEL_HATCH("parallel_hatch"),
    CONFIGURATION("configuration"),
    DATA_ACCESS_INPUT("data_access_input"),
    DATA_ACCESS_OUTPUT("data_access_output"),
    ACTIVE_CRAFTING("active_crafting_module");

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
