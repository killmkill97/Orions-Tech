package dev.oriontech.neoforge.material;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 서버에서 읽거나 연산하지 않는 클라이언트 시각 설정. */
public final class LifeSettings {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue SIZE,HISTORY,LOW_POPULATION,LOW_CHANGE_GENERATIONS,INJECTION_ATTEMPTS;
    public static final ModConfigSpec.DoubleValue GENERATIONS,RISE,DECAY,FADE,LOW_CHANGE;
    public static final ModConfigSpec.ConfigValue<String> COLOR;
    static {
        var b=new ModConfigSpec.Builder();
        SIZE=b.comment("공유 시뮬레이션 한 변 셀 수. 적용하려면 리소스를 다시 불러온다.").defineInRange("gridSize",16,16,256);
        GENERATIONS=b.defineInRange("generationsPerSecond",16.0,0.1,60.0);
        RISE=b.defineInRange("riseSeconds",0.3,0.01,10.0);
        DECAY=b.defineInRange("afterglowSeconds",0.75,0.01,30.0);
        FADE=b.defineInRange("reactivationFadeSeconds",0.8,0.1,10.0);
        HISTORY=b.defineInRange("historyGenerations",128,4,512);
        LOW_POPULATION=b.defineInRange("lowPopulation",24,0,65536);
        LOW_CHANGE=b.defineInRange("lowChangeFraction",0.002,0.0,1.0);
        LOW_CHANGE_GENERATIONS=b.defineInRange("lowChangeGenerations",32,2,1024);
        INJECTION_ATTEMPTS=b.defineInRange("injectionsBeforeReset",2,1,16);
        COLOR=b.define("cellColor","#55FFD5",v->v instanceof String s&&s.matches("#[0-9a-fA-F]{6}"));
        SPEC=b.build();
    }
    private LifeSettings(){}
}
