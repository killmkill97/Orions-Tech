package dev.oriontech.neoforge.machine;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Display settings only. Server-side processing and progress stay unchanged. */
public final class MachineGuiConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue MACHINE_PROGRESS;
    public static final ModConfigSpec.IntValue VOLTAGE_ANIMATION_MS;

    static {
        var builder = new ModConfigSpec.Builder();
        MACHINE_PROGRESS = builder.comment("Use machine-specific progress sprites in single machines and EMI. Set false for arrows.")
                .define("machineProgress", false);
        VOLTAGE_ANIMATION_MS = builder.comment("Voltage selector animation duration in milliseconds. Set 0 for instant transitions.")
                .defineInRange("voltageAnimationMs", 200, 0, 600);
        SPEC = builder.build();
    }

    private MachineGuiConfig() {}
}
