package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.oriontech.neoforge.registry.ModTanks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import java.util.*;

/** 아이템의 저장 컴포넌트를 읽어 유리 안쪽에 유체를 먼저 그린다. BE나 새 텍스처는 만들지 않는다. */
@EventBusSubscriber(modid="orionstech",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class FluidTankItemModels {
    private FluidTankItemModels(){}
    private static final float[][][] FACES={
        {{0,0,0},{1,0,0},{1,0,1},{0,0,1}},{{0,1,1},{1,1,1},{1,1,0},{0,1,0}},
        {{1,0,0},{0,0,0},{0,1,0},{1,1,0}},{{0,0,1},{1,0,1},{1,1,1},{0,1,1}},
        {{0,0,0},{0,0,1},{0,1,1},{0,1,0}},{{1,0,1},{1,0,0},{1,1,0},{1,1,1}}
    };
    @SubscribeEvent public static void bake(ModelEvent.ModifyBakingResult event){
        for(var tank:ModTanks.TANKS){
            event.getModels().computeIfPresent(new ModelResourceLocation(tank.item().getId(),"inventory"),
                    (id,model)->new TankModel(model,tank.capacity()));
        }
    }
    static float surface(int amount,int capacity){return .0625F+.875F*Math.clamp(amount/(float)capacity,.001F,1F);}
    static List<BakedQuad> fluidQuads(TextureAtlasSprite sprite,int tint,int amount,int capacity,boolean luminous){
        // BakedQuad의 정점 색은 ABGR이다. 유체 확장의 ARGB 알파도 유지한다.
        if((tint>>>24)==0)tint|=0xFF000000;
        int color=(tint&0xFF00FF00)|((tint>>>16)&255)|((tint&255)<<16);
        float min=.0625F,max=.9375F,top=surface(amount,capacity);
        var quads=new ArrayList<BakedQuad>(6);
        for(var face:Direction.values()){
            int[] data=new int[32];var points=FACES[face.ordinal()];
            int normal=(face.getStepX()*127&255)|((face.getStepY()*127&255)<<8)|((face.getStepZ()*127&255)<<16);
            for(int i=0;i<4;i++){
                int at=i*8;data[at]=Float.floatToRawIntBits(min+(max-min)*points[i][0]);
                data[at+1]=Float.floatToRawIntBits(min+(top-min)*points[i][1]);
                data[at+2]=Float.floatToRawIntBits(min+(max-min)*points[i][2]);data[at+3]=color;
                data[at+4]=Float.floatToRawIntBits(i==0||i==3?sprite.getU0():sprite.getU1());
                data[at+5]=Float.floatToRawIntBits(i<2?sprite.getV1():sprite.getV0());
                data[at+6]=luminous?LightTexture.FULL_BRIGHT:0;data[at+7]=normal;
            }
            quads.add(new BakedQuad(data,-1,face,sprite,true,false));
        }
        return List.copyOf(quads);
    }
    private static final class TankModel extends BakedModelWrapper<BakedModel>{
        // 새 모델이 베이크될 때 캐시도 교체되어 이전 아틀라스 참조를 버린다.
        private final Map<SimpleFluidContent,List<BakedModel>> cache=new LinkedHashMap<>(128,.75F,true){
            @Override protected boolean removeEldestEntry(Map.Entry<SimpleFluidContent,List<BakedModel>> entry){return size()>128;}
        };
        private final List<BakedModel> empty;
        private final int capacity;
        TankModel(BakedModel model,int capacity){super(model);empty=List.of(model);this.capacity=capacity;}
        @Override public BakedModel applyTransform(ItemDisplayContext context,PoseStack poses,boolean left){originalModel.applyTransform(context,poses,left);return this;}
        @Override public List<BakedModel> getRenderPasses(ItemStack stack,boolean fabulous){
            var content=stack.getOrDefault(ModTanks.CONTENT.get(),SimpleFluidContent.EMPTY);
            if(content.isEmpty())return empty;
            return cache.computeIfAbsent(content,key->{
                var fluid=key.copy();var extension=IClientFluidTypeExtensions.of(fluid.getFluid());var texture=extension.getStillTexture(fluid);
                var sprite=Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(texture==null?ResourceLocation.withDefaultNamespace("block/water_still"):texture);
                var quads=fluidQuads(sprite,extension.getTintColor(fluid),fluid.getAmount(),capacity,fluid.getFluidType().getLightLevel(fluid)>0);
                return List.of(new FluidModel(originalModel,quads),originalModel);
            });
        }
    }
    private static final class FluidModel extends BakedModelWrapper<BakedModel>{
        private final List<BakedQuad> quads;
        private static final List<RenderType> TYPES=List.of(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
        FluidModel(BakedModel model,List<BakedQuad> quads){super(model);this.quads=quads;}
        @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random){return side==null?quads:List.of();}
        @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random,ModelData data,RenderType type){return getQuads(state,side,random);}
        @Override public List<RenderType> getRenderTypes(ItemStack stack,boolean fabulous){return TYPES;}
    }
}
