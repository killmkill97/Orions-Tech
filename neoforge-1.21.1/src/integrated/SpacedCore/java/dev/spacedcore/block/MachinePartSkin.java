package dev.spacedcore.block;

import java.util.Locale;
import net.minecraft.util.StringRepresentable;

public enum MachinePartSkin implements StringRepresentable {
    NONE("none"),
    ELECTRIC_BLAST_FURNACE("electric_blast_furnace"),
    MEGA_ELECTRIC_BLAST_FURNACE("mega_electric_blast_furnace"),
    SINTERING_FURNACE("sintering_furnace"),
    SCANNER("scanner"),
    RESEARCH_PLANNING_OFFICE("research_planning_office"),
    SUPERCOMPUTER("supercomputer"),
    FABRICATION_ARRAY("fabrication_array"),
    PARTICLE_ACCELERATOR("particle_accelerator"),
    COOLING_TOWER("cooling_tower"),
    HEAT_EXCHANGER("heat_exchanger"),
    LARGE_STEAM_TURBINE("large_steam_turbine"),
    FISSION_REACTOR("fission_reactor"),
    FUSION_REACTOR("fusion_reactor"),
    PLASMA_TURBINE("plasma_turbine"),
    CELESTIAL_CONTROL_TOWER("celestial_control_tower"),
    OBSERVATORY("observatory");

    private final String serializedName;

    MachinePartSkin(String serializedName) {
        this.serializedName = serializedName;
    }

    @Override
    public String getSerializedName() {
        return this.serializedName;
    }

    public static MachinePartSkin byMachinePath(String path) {
        String normalized = path.toLowerCase(Locale.ROOT);
        if ("scanner".equals(normalized)) {
            return SCANNER;
        }
        if ("research_planning_office".equals(normalized)) {
            return RESEARCH_PLANNING_OFFICE;
        }
        if ("supercomputer".equals(normalized)) {
            return SUPERCOMPUTER;
        }
        if ("electric_blast_furnace".equals(normalized)) {
            return ELECTRIC_BLAST_FURNACE;
        }
        if ("mega_electric_blast_furnace".equals(normalized)) {
            return MEGA_ELECTRIC_BLAST_FURNACE;
        }
        if ("sintering_furnace".equals(normalized)) {
            return SINTERING_FURNACE;
        }
        if ("multi_smelter".equals(normalized)) {
            return SINTERING_FURNACE;
        }
        if ("fabrication_array".equals(normalized)) {
            return FABRICATION_ARRAY;
        }
        if ("particle_accelerator".equals(normalized)) {
            return PARTICLE_ACCELERATOR;
        }
        if ("cooling_tower".equals(normalized)) {
            return COOLING_TOWER;
        }
        if ("heat_exchanger".equals(normalized)) {
            return HEAT_EXCHANGER;
        }
        if ("large_steam_turbine".equals(normalized)) {
            return LARGE_STEAM_TURBINE;
        }
        if ("fission_reactor".equals(normalized)) {
            return FISSION_REACTOR;
        }
        if ("fusion_reactor".equals(normalized)) {
            return FUSION_REACTOR;
        }
        if ("plasma_turbine".equals(normalized)) {
            return PLASMA_TURBINE;
        }
        if ("celestial_control_tower".equals(normalized)) {
            return CELESTIAL_CONTROL_TOWER;
        }
        if ("observatory".equals(normalized)) {
            return OBSERVATORY;
        }
        return NONE;
    }
}
