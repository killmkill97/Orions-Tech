package dev.oriontech.neoforge.machine;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Independent, opt-in server rules. Never assume a live world during registry bootstrap. */
public final class MachineHazardConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
    public static final ModConfigSpec.BooleanValue VIOLENT_EXPLOSIONS = option("violentExplosions",
            "Machine blasts destroy nearby blocks. Machines destroyed by explosions trigger further blasts.");
    public static final ModConfigSpec.BooleanValue VIOLENT_SHORT_CIRCUITS = option("violentShortCircuits",
            "Burning a wire also blows up one connected machine. A successful fuse trip prevents this.");
    public static final ModConfigSpec.BooleanValue RAIN_EXPLOSIONS = option("rainExplosions",
            "Machines exposed to rain explode. A roof keeps them dry.");
    public static final ModConfigSpec.BooleanValue LIGHTNING_EXPLOSIONS = option("lightningExplosions",
            "Machines in the 5 x 5 x 5 cube centered on a lightning strike explode.");
    public static final ModConfigSpec.BooleanValue OVERCURRENT_EXPLOSIONS = option("overcurrentExplosions",
            "Receiving at least 2 A in one tick, summed across inputs, destroys the receiving machine.");
    public static final ModConfigSpec.BooleanValue BUFFER_LEAKAGE = option("bufferLeakage",
            "Machine buffers lose 2% of their stored FE every 20 ticks, rounded up.");
    public static final ModConfigSpec.BooleanValue QUADRUPLE_LINE_LOSS = option("quadrupleLineLoss",
            "Multiply the wire loss coefficient by four before rounding. Lossless wires remain lossless.");
    public static final ModConfigSpec.BooleanValue WATER_EXPLOSIONS = option("waterExplosions",
            "Electrical machines explode in contact with water on any face, including flowing water.");
    public static final ModConfigSpec.BooleanValue EXPLOSION_DAMAGE = option("explosionDamage",
            "Machine blasts hurt and knock back nearby entities independently of block destruction.");
    public static final ModConfigSpec.BooleanValue PRESSURE_EXPLOSIONS = option("pressureExplosions",
            "Machines explode when a player stands on top of them.");
    public static final ModConfigSpec SPEC = BUILDER.build();

    private MachineHazardConfig() {}

    private static ModConfigSpec.BooleanValue option(String key, String description) {
        return BUILDER.translation("orionstech.configuration." + key).comment(description).define(key, false);
    }

    public static boolean enabled(ModConfigSpec.BooleanValue flag) {
        return SPEC.isLoaded() && flag.getAsBoolean();
    }
}
