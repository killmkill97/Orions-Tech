package dev.oriontech.neoforge.client.life;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.oriontech.common.OrionTech;
import dev.oriontech.neoforge.material.LifeSettings;
import dev.oriontech.neoforge.material.NoiseSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import java.io.IOException;
import java.util.*;

/** 고정 수의 아틀라스 영역만 갱신한다. 블록 수와 업로드/연산량은 무관하다. */
@EventBusSubscriber(modid=OrionTech.MOD_ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class LifeTextures {
    private record Tile(TextureAtlasSprite sprite,int simulation,int[] mask,boolean liquid,boolean noise){}
    private static final ArrayList<Tile> TILES=new ArrayList<>();
    private static final LifeSimulation[] SIMULATIONS=new LifeSimulation[4];
    private static TextureAtlas atlas;
    private static long previous,uploaded;
    private static boolean listening;
    private static LifeSimulation.Rules activeRules=new LifeSimulation.Rules(16,.3,.75,.8,24,.002,32,2);
    private static int cellColor=0x55FFD5,noiseDark=0,noiseLight=0xFFFFFF;
    private static float noiseStrength=.6F;
    private static double noiseRate=20;
    public static ResourceLocation id(String path){return ResourceLocation.fromNamespaceAndPath("orionstech",path);}
    @SubscribeEvent public static void stitched(TextureAtlasStitchedEvent event){
        if(!event.getAtlas().location().equals(TextureAtlas.LOCATION_BLOCKS))return;
        // NativeImage 배열은 아틀라스가 소유하고 재로드/종료 때 해제한다. 여기서는 참조만 교체한다.
        TILES.clear();atlas=event.getAtlas();previous=uploaded=0;
        int size=LifeSettings.SPEC.isLoaded()?LifeSettings.SIZE.get():16;
        int history=LifeSettings.SPEC.isLoaded()?LifeSettings.HISTORY.get():128;
        activeRules=readRules();
        appearance();
        for(int i=0;i<4;i++)SIMULATIONS[i]=new LifeSimulation(size,0x4f52494f4eL+104729L*i,history);
        try {
            for(String form:List.of("ingot","plate","foil","dust","ring","rotor","rod")){
                String base=form.equals("ingot")?"ingot_3":form;
                add("item/life/"+form,Math.floorMod(form.hashCode(),4),"item/"+base,false,false);
            }
            for(int i=0;i<4;i++)add("block/life/pattern_"+i,i,"block/meterial_block_tint",false,false);
            add("block/fluid/molten_computronium",0,"block/fluid/molten_metal",true,false);
            add("block/fluid/molten_magmatter",0,"block/fluid/molten_metal",true,true);
        }catch(IOException error){throw new IllegalStateException("Cannot load shared material masks",error);}
        if(!listening){net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(LifeTextures::frame);listening=true;}
    }
    private static void add(String path,int simulation,String source,boolean liquid,boolean noise)throws IOException {
        var sprite=atlas.getSprite(id(path));if(!sprite.contents().name().equals(id(path)))throw new IllegalStateException("Missing material sprite: "+path);
        int[] mask=new int[64*64];
        try(var stream=Minecraft.getInstance().getResourceManager().open(id("textures/"+source+".png"));var image=NativeImage.read(stream)){
            for(int y=0;y<64;y++)for(int x=0;x<64;x++)mask[y*64+x]=image.getPixelRGBA(x*image.getWidth()/64,y*Math.min(image.getWidth(),image.getHeight())/64);
        }
        TILES.add(new Tile(sprite,simulation,mask,liquid,noise));
    }
    @SubscribeEvent public static void config(net.neoforged.fml.event.config.ModConfigEvent.Reloading event){
        if(event.getConfig().getSpec()==LifeSettings.SPEC||event.getConfig().getSpec()==NoiseSettings.SPEC){activeRules=readRules();appearance();}
    }
    private static void appearance(){
        cellColor=LifeSettings.SPEC.isLoaded()?Integer.parseInt(LifeSettings.COLOR.get().substring(1),16):0x55FFD5;
        if(NoiseSettings.SPEC.isLoaded()){
            noiseDark=Integer.parseInt(NoiseSettings.DARK.get().substring(1),16);noiseLight=Integer.parseInt(NoiseSettings.LIGHT.get().substring(1),16);
            noiseStrength=NoiseSettings.STRENGTH.get().floatValue();noiseRate=NoiseSettings.UPDATES.get();
        }
    }
    private static LifeSimulation.Rules readRules(){
        if(!LifeSettings.SPEC.isLoaded())return new LifeSimulation.Rules(16,.3,.75,.8,24,.002,32,2);
        return new LifeSimulation.Rules(LifeSettings.GENERATIONS.get(),LifeSettings.RISE.get(),LifeSettings.DECAY.get(),LifeSettings.FADE.get(),LifeSettings.LOW_POPULATION.get(),LifeSettings.LOW_CHANGE.get(),LifeSettings.LOW_CHANGE_GENERATIONS.get(),LifeSettings.INJECTION_ATTEMPTS.get());
    }
    private static void frame(RenderFrameEvent.Pre event){
        if(atlas==null||TILES.isEmpty())return;
        long now=System.nanoTime();double elapsed=previous==0?0:(now-previous)*1e-9;previous=now;
        for(var simulation:SIMULATIONS)simulation.advance(elapsed,activeRules);
        // 밝기 보간은 매 프레임 연산하되 업로드는 최대 60Hz로 제한한다.
        if(now-uploaded<16_000_000L)return;uploaded=now;
        int color=cellColor;
        int oldUnit=com.mojang.blaze3d.platform.GlStateManager._getActiveTexture();
        RenderSystem.activeTexture(33984);
        int oldTexture=org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_TEXTURE_BINDING_2D);atlas.bind();
        int min=org.lwjgl.opengl.GL11.glGetTexParameteri(3553,10241),mag=org.lwjgl.opengl.GL11.glGetTexParameteri(3553,10240);
        int wrapS=org.lwjgl.opengl.GL11.glGetTexParameteri(3553,10242),wrapT=org.lwjgl.opengl.GL11.glGetTexParameteri(3553,10243);
        try{for(var tile:TILES)upload(tile,color,now);}finally{
            // NativeImage.upload는 필터/랩 설정도 바꾼다. 다른 재료의 밉맵/필터를 건드리지 않는다.
            com.mojang.blaze3d.platform.GlStateManager._texParameter(3553,10241,min);
            com.mojang.blaze3d.platform.GlStateManager._texParameter(3553,10240,mag);
            com.mojang.blaze3d.platform.GlStateManager._texParameter(3553,10242,wrapS);
            com.mojang.blaze3d.platform.GlStateManager._texParameter(3553,10243,wrapT);
            com.mojang.blaze3d.platform.GlStateManager._bindTexture(oldTexture);RenderSystem.activeTexture(oldUnit);
        }
    }
    private static void upload(Tile tile,int color,long now){
        var images=tile.sprite.contents().byMipLevel;var image=images[0];var simulation=SIMULATIONS[tile.simulation];
        int frame=(int)(now*1e-9*noiseRate);
        // 블록은 한 면에 전체 격자를 표시한다. 좌표로 고른 프로필별 순환 오프셋도 공유한다.
        boolean blockPattern=tile.sprite.contents().name().getPath().startsWith("block/life/");
        int offsetX=blockPattern?tile.simulation*11:0,offsetY=blockPattern?tile.simulation*7:0;
        for(int y=0;y<64;y++)for(int x=0;x<64;x++){
            int source=tile.mask[y*64+x];
            float brightness=simulation.brightness(x*simulation.size()/64+offsetX,y*simulation.size()/64+offsetY);
            int pixel=tile.noise?MaterialPixels.noise(source,x,y,frame,noiseStrength,noiseDark,noiseLight):tile.liquid?MaterialPixels.molten(source,brightness,color):MaterialPixels.glow(source,brightness,color);
            image.setPixelRGBA(x,y,pixel);
        }
        for(int level=1;level<images.length;level++){
            var parent=images[level-1];var mip=images[level];
            for(int y=0;y<mip.getHeight();y++)for(int x=0;x<mip.getWidth();x++){
                int a=0,r=0,g=0,b=0;for(int dy=0;dy<2;dy++)for(int dx=0;dx<2;dx++){int c=parent.getPixelRGBA(x*2+dx,y*2+dy);a+=c>>>24;r+=c&255;g+=(c>>>8)&255;b+=(c>>>16)&255;}
                mip.setPixelRGBA(x,y,((a/4)<<24)|((b/4)<<16)|((g/4)<<8)|(r/4));
            }
        }
        for(int level=0;level<images.length;level++)images[level].upload(level,tile.sprite.getX()>>level,tile.sprite.getY()>>level,false);
    }
    private LifeTextures(){}
}

