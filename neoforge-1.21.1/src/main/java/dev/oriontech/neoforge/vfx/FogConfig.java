package dev.oriontech.neoforge.vfx;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 클라이언트 전용 설정: 이펙트 on/off와 밀도. */
public final class FogConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.DoubleValue DENSITY;

    static {
        var b = new ModConfigSpec.Builder();
        ENABLED = b.comment("유틸리티 포그 이펙트 표시").define("enabled", true);
        DENSITY = b.comment("입자 밀도 (낮출수록 가벼움)").defineInRange("density", 1.0, 0.2, 1.0);
        SPEC = b.build();
    }

    private FogConfig() {}
}
