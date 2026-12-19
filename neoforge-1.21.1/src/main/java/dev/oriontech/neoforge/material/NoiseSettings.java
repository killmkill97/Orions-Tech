package dev.oriontech.neoforge.material;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 원본 실루엣/명암은 유지하고 화면 노이즈의 외형만 조절한다. */
public final class NoiseSettings {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.ConfigValue<String> DARK,LIGHT;
    public static final ModConfigSpec.DoubleValue STRENGTH,PIXEL_SIZE,UPDATES,LOD_START,LOD_END;
    public static final ModConfigSpec.IntValue BLOCK_DISTANCE;
    static {
        var b=new ModConfigSpec.Builder();b.push("magmatter");
        DARK=b.comment("어두운 노이즈 색상, #RRGGBB").define("darkColor","#000000",v->v instanceof String s&&s.matches("#[0-9a-fA-F]{6}"));
        LIGHT=b.comment("밝은 노이즈 색상, #RRGGBB").define("lightColor","#FFFFFF",v->v instanceof String s&&s.matches("#[0-9a-fA-F]{6}"));
        STRENGTH=b.defineInRange("strength",0.6,0.0,1.0);
        PIXEL_SIZE=b.comment("GUI 픽셀 기준 노이즈 크기. 월드 렌더링에도 같은 화면 크기를 사용한다.").defineInRange("pixelSize",1.0,0.25,32.0);
        UPDATES=b.comment("모든 재료가 공유하는 실시간 노이즈의 초당 갱신 횟수").defineInRange("updatesPerSecond",20.0,0.1,120.0);
        BLOCK_DISTANCE=b.comment("설치 블록의 최대 표시 거리. 로드된 청크와 안개/시야 판정은 그대로 적용한다.").defineInRange("blockViewDistance",256,64,1024);
        LOD_START=b.comment("한 화면 픽셀에 포함된 원본 텍셀 수가 이 값부터 노이즈를 부드럽게 평균화한다.").defineInRange("lodStartTexels",0.5,0.25,8.0);
        LOD_END=b.comment("이 텍셀 수 이상에서는 움직이는 노이즈 대신 고정 평균색을 사용한다. 시작값보다 크게 보정한다.").defineInRange("lodEndTexels",4.0,0.5,32.0);
        b.pop();SPEC=b.build();
    }
    private NoiseSettings(){}
}


