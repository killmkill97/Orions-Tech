package dev.spacedcore.multiblock;

import java.util.Locale;

public enum PartRole {
    ITEM_INPUT("item_input"),
    ITEM_OUTPUT("item_output"),
    FLUID_INPUT("fluid_input"),
    FLUID_OUTPUT("fluid_output"),
    DATA_INPUT("data_input"),
    SNET("snet"),
    ENERGY_INPUT("energy_input"),
    ENERGY_OUTPUT("energy_output"),
    ROTOR_HOLDER("rotor_holder"),
    PARALLEL_HATCH("parallel_hatch"),
    PATTERN_BUFFER("pattern_buffer"),
    PARTICLE_SPEED_METER("particle_speed_meter");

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
