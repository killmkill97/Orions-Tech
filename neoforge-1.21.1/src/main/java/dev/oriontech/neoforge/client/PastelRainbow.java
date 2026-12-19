package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.MapCodec;
import dev.oriontech.common.OrionTech;
import dev.oriontech.neoforge.registry.ModSolidCasings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceType;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.util.FastColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterSpriteSourceTypesEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

import java.io.IOException;
import java.util.List;

/** 리로드 때만 프레임을 만든다. 아틀라스가 보간, 밉맵, 업로드와 해제를 맡는다. */
@EventBusSubscriber(modid=OrionTech.MOD_ID,value=Dist.CLIENT)
public final class PastelRainbow implements SpriteSource {
    public static final ResourceLocation FULL=ResourceLocation.fromNamespaceAndPath(OrionTech.MOD_ID,"rainbow");
    private static final SpriteSourceType TYPE=new SpriteSourceType(MapCodec.unit(new PastelRainbow()));
    private static final ResourceLocation OFFSET=FULL.withSuffix("_offset");
    private static final int SIZE=16, FRAMES=2*SIZE, TICKS_PER_FRAME=5;
    private static final int[] COLORS={
            0xFF94AB,0xFFC18F,0xFFF098,0xB1F39D,
            0x83EBD6,0x91CAFF,0xB1A2FF,0xF1A1EB
    };
    private static final int PERIOD=FRAMES*TICKS_PER_FRAME;
    private static final int[] PALETTE=palette();
    private static final AnimationMetadataSection STILL_MASK=
            new AnimationMetadataSection(List.of(),SIZE,SIZE,TICKS_PER_FRAME,true);

    private PastelRainbow() {}

    @SubscribeEvent
    public static void register(RegisterSpriteSourceTypesEvent event) {
        event.register(FULL,TYPE);
    }

    @Override public SpriteSourceType type(){return TYPE;}

    @Override public void run(ResourceManager manager,Output output) {
        output.add(FULL,loader->generate(FULL,null,0,STILL_MASK));
        output.add(OFFSET,loader->generate(OFFSET,null,SIZE,STILL_MASK));
        // textures/rainbow/<name>.png → 모델에서 orionstech:rainbow/<name>으로 사용한다.
        manager.listResources("textures/rainbow",file->file.getNamespace().equals(OrionTech.MOD_ID)
                && file.getPath().endsWith(".png")).forEach((file,resource)->{
            var id=TEXTURE_ID_CONVERTER.fileToId(file);
            output.add(id,loader->masked(id,resource,0));
        });
        for(var module:ModSolidCasings.CNC_MODULES) {
            var file=FULL.withPath("textures/block/"+module.id()+"_rbmask.png");
            var sprite=FULL.withSuffix("/"+module.id());
            manager.getResource(file).ifPresent(resource->{
                output.add(sprite,loader->masked(sprite,resource,0));
                var shifted=sprite.withSuffix("_offset");
                output.add(shifted,loader->masked(shifted,resource,SIZE));
            });
        }
    }

    private static SpriteContents masked(ResourceLocation id,Resource resource,int offset) {
        try(var stream=resource.open();var mask=NativeImage.read(stream)) {
            if(mask.getWidth()!=SIZE || mask.getHeight()%SIZE!=0) {
                LogUtils.getLogger().warn("Expected a vertical strip of 16x16 rainbow masks for {}, got {}x{}",id,mask.getWidth(),mask.getHeight());
                return null;
            }
            var animation=mask.getHeight()==SIZE ? STILL_MASK
                    : resource.metadata().getSection(AnimationMetadataSection.SERIALIZER).orElse(STILL_MASK);
            int step=animation.getDefaultFrameTime();
            if(step<=0 || PERIOD%step!=0 || (PERIOD/step)%(mask.getHeight()/SIZE)!=0) {
                LogUtils.getLogger().warn("Rainbow mask {} does not loop in {} ticks",id,PERIOD);
                return null;
            }
            return generate(id,mask,offset,animation);
        } catch(IOException error) {
            LogUtils.getLogger().warn("Cannot read rainbow mask {}",id,error);
            return null;
        }
    }

    private static int[] palette() {
        int[] palette=new int[PERIOD];
        for(int i=0;i<PERIOD;i++) {
            float phase=(float)i*COLORS.length/PERIOD;
            int index=(int)phase;
            int rgb=FastColor.ARGB32.lerp(phase-index,COLORS[index],COLORS[(index+1)%COLORS.length]);
            palette[i]=FastColor.ABGR32.fromArgb32(rgb);
        }
        return palette;
    }

    private static SpriteContents generate(ResourceLocation id,NativeImage mask,int offset,AnimationMetadataSection animation) {
        int step=animation.getDefaultFrameTime();
        int frames=PERIOD/step;
        var strip=new NativeImage(SIZE,SIZE*frames,false);
        // 마스크와 원본 그림은 같은 프레임을 사용하고, 색띠는 공통 160틱 주기로 흐른다.
        for(int frame=0;frame<frames;frame++) {
            int row=mask==null ? 0 : frame*SIZE%mask.getHeight();
            for(int y=0;y<SIZE;y++)for(int x=0;x<SIZE;x++) {
                int pixel=mask==null?0xFFFFFFFF:mask.getPixelRGBA(x,row+y);
                int alpha=FastColor.ABGR32.alpha(pixel)*FastColor.ABGR32.red(pixel)/255;
                int color=PALETTE[Math.floorMod((x+y+offset)*TICKS_PER_FRAME-frame*step,PERIOD)];
                strip.setPixelRGBA(x,frame*SIZE+y,FastColor.ABGR32.color(alpha,color));
            }
        }
        var metadata=new ResourceMetadata.Builder().put(AnimationMetadataSection.SERIALIZER,
                new AnimationMetadataSection(List.of(),SIZE,SIZE,step,animation.isInterpolatedFrames())).build();
        return new SpriteContents(id,new FrameSize(SIZE,SIZE),strip,metadata);
    }

    public static void draw(GuiGraphics graphics,ResourceLocation sprite,int x,int y,int width,int height) {
        var tile=Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(sprite);
        graphics.blit(x,y,0,width,height,tile,1,1,1,1);
    }

    public static IClientFluidTypeExtensions fluid(ResourceLocation sprite) {
        return new IClientFluidTypeExtensions() {
            @Override public ResourceLocation getStillTexture(){return sprite;}
            @Override public ResourceLocation getFlowingTexture(){return sprite;}
        };
    }
}
