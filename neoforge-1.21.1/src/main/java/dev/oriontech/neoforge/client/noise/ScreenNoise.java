package dev.oriontech.neoforge.client.noise;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import java.util.*;
import java.util.function.Supplier;

/** 프로필별 단일 렌더 배치. 모든 모델이 같은 화면 좌표/프레임 시각을 사용한다. */
public abstract class ScreenNoise extends RenderType {
    private ScreenNoise(){super("unused_noise_factory",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,256,false,false,()->{},()->{});}
    private static ShaderInstance shader;
    private static final long START=System.nanoTime();
    private static double frameSeconds;
    private static boolean listening;
    private static final Map<String,Supplier<NoiseStyle>> PROFILES=new HashMap<>();
    private static final Map<String,RenderType> TYPES=new HashMap<>();
    static {registerProfile("magmatter",NoiseStyle::magmatter);}
    public static void registerProfile(String id,Supplier<NoiseStyle> style){PROFILES.put(id,Objects.requireNonNull(style));}
    public static void shaders(RegisterShadersEvent event)throws java.io.IOException{
        if(!listening){net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(ScreenNoise::frame);listening=true;}
        event.registerShader(new ShaderInstance(event.getResourceProvider(),ResourceLocation.parse("orionstech:screen_noise"),DefaultVertexFormat.NEW_ENTITY),loaded->shader=loaded);
    }
    private static void frame(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre event){frameSeconds=(System.nanoTime()-START)/1_000_000_000.0;}
    private static ShaderInstance configured(String id){
        if(shader==null)return GameRenderer.getRendertypeEntityCutoutShader();
        var style=PROFILES.get(id).get();
        shader.safeGetUniform("NoiseFrame").set((int)((long)Math.floor(frameSeconds*style.updatesPerSecond())&0x7FFFFFFF));
        shader.safeGetUniform("NoiseStrength").set(style.strength());
        shader.safeGetUniform("NoisePixelSize").set(style.pixelSize()*(float)Minecraft.getInstance().getWindow().getGuiScale());
        var settings=dev.oriontech.neoforge.material.NoiseSettings.SPEC;
        float start=settings.isLoaded()?dev.oriontech.neoforge.material.NoiseSettings.LOD_START.get().floatValue():.5F;
        float end=settings.isLoaded()?dev.oriontech.neoforge.material.NoiseSettings.LOD_END.get().floatValue():4F;
        shader.safeGetUniform("NoiseLodStart").set(start);
        shader.safeGetUniform("NoiseLodEnd").set(Math.max(start+.01F,end));
        color("NoiseDark",style.dark());color("NoiseLight",style.light());return shader;
    }
    private static void color(String name,int rgb){shader.safeGetUniform(name).set(((rgb>>16)&255)/255F,((rgb>>8)&255)/255F,(rgb&255)/255F);}
    public static RenderType type(String id){
        if(!PROFILES.containsKey(id))throw new IllegalArgumentException("Unknown noise profile: "+id);
        return TYPES.computeIfAbsent(id,key->create("ot_screen_noise_"+key,DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,1536,true,false,
            CompositeState.builder().setShaderState(new ShaderStateShard(()->configured(key)))
                .setTextureState(new TextureStateShard(TextureAtlas.LOCATION_BLOCKS,false,false))
                .setTransparencyState(NO_TRANSPARENCY).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(true)));
    }
}

