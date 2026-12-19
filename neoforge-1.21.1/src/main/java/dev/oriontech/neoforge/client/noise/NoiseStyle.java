package dev.oriontech.neoforge.client.noise;

import dev.oriontech.neoforge.material.NoiseSettings;

/** 공용 렌더 타입에 연결하는 불변 외형 프로필. */
public record NoiseStyle(int dark,int light,float strength,float pixelSize,double updatesPerSecond) {
    public static NoiseStyle magmatter(){
        if(!NoiseSettings.SPEC.isLoaded())return new NoiseStyle(0x000000,0xFFFFFF,.6F,1,20);
        return new NoiseStyle(Integer.parseInt(NoiseSettings.DARK.get().substring(1),16),Integer.parseInt(NoiseSettings.LIGHT.get().substring(1),16),NoiseSettings.STRENGTH.get().floatValue(),NoiseSettings.PIXEL_SIZE.get().floatValue(),NoiseSettings.UPDATES.get());
    }
}
