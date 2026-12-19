package dev.oriontech.neoforge.client.life;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.oriontech.common.OrionTech;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.*;
import net.neoforged.neoforge.client.model.data.*;
import java.util.*;

/** 일반 청크의 solid/translucent 배치를 유지한다. BE/블록별 렌더 호출은 없다. */
@EventBusSubscriber(modid=OrionTech.MOD_ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class LifeModels {
    private static final ModelProperty<Integer> POSITION=new ModelProperty<>();
    public static int positionKey(int x,int y,int z){
        // 청크/영역으로 묶지 않고 개별 블록 좌표를 섞는다. 같은 위치는 항상 같은 공유 결과를 쓴다.
        long hash=x*0x632BE59BD9B4E019L^y*0x9E3779B97F4A7C15L^z*0xC6BC279692B5C323L;
        hash=(hash^(hash>>>30))*0xBF58476D1CE4E5B9L;
        hash=(hash^(hash>>>27))*0x94D049BB133111EBL;
        return (int)(hash^(hash>>>31))&3;
    }
    @SubscribeEvent public static void bake(ModelEvent.ModifyBakingResult event){
        event.getModels().replaceAll((id,model)->{
            if(!id.id().getNamespace().equals("orionstech")||!id.id().getPath().startsWith("computronium_"))return model;
            return id.getVariant().equals("inventory")?new ItemModel(model):new BlockModel(model,event.getTextureGetter());
        });
    }
    private static boolean pattern(BakedQuad quad){return quad.getSprite().contents().name().getPath().contains("/life/");}
    private static BakedQuad emissive(BakedQuad quad){
        var copy=new BakedQuad(quad.getVertices().clone(),-1,quad.getDirection(),quad.getSprite(),false,quad.hasAmbientOcclusion());
        QuadTransformers.settingEmissivity(15).processInPlace(copy);return copy;
    }
    private static final class ItemModel extends BakedModelWrapper<BakedModel> {
        private final List<BakedQuad>[] quads;
        private final List<BakedModel> passes;
        private final List<RenderType> types=List.of(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
        @SuppressWarnings("unchecked") ItemModel(BakedModel model){
            super(model);quads=new List[7];var random=RandomSource.create(0);
            for(int i=0;i<7;i++){var side=i==6?null:Direction.values()[i];quads[i]=model.getQuads(null,side,random).stream().map(q->pattern(q)?emissive(q):q).toList();}passes=List.of(this);
        }
        @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random){return quads[side==null?6:side.ordinal()];}
        @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random,ModelData data,RenderType type){return getQuads(state,side,random);}
        @Override public BakedModel applyTransform(ItemDisplayContext context,PoseStack pose,boolean left){originalModel.applyTransform(context,pose,left);return this;}
        @Override public List<BakedModel> getRenderPasses(ItemStack stack,boolean fabulous){return passes;}
        @Override public List<RenderType> getRenderTypes(ItemStack stack,boolean fabulous){return types;}
    }
    private static final class BlockModel extends BakedModelWrapper<BakedModel> {
        private final List<BakedQuad>[] base;
        private final List<BakedQuad>[][] glow;
        private static final ChunkRenderTypeSet TYPES=ChunkRenderTypeSet.of(RenderType.solid(),RenderType.translucent());
        @SuppressWarnings("unchecked") BlockModel(BakedModel model,java.util.function.Function<Material,TextureAtlasSprite> textures){
            super(model);base=new List[7];glow=new List[4][6];var random=RandomSource.create(0);
            for(int face=0;face<7;face++){
                var side=face==6?null:Direction.values()[face];var source=model.getQuads(null,side,random);
                base[face]=source.stream().filter(q->!pattern(q)).toList();if(side==null)continue;
                var patterns=source.stream().filter(LifeModels::pattern).toList();
                for(int sim=0;sim<4;sim++){
                    var sprite=textures.apply(new Material(TextureAtlas.LOCATION_BLOCKS,LifeTextures.id("block/life/pattern_"+sim)));
                    var converted=new ArrayList<BakedQuad>(patterns.size());
                    for(var q:patterns){
                        int[] vertices=q.getVertices().clone();var old=q.getSprite();int stride=vertices.length/4;
                        for(int i=0;i<4;i++){
                            float ou=Float.intBitsToFloat(vertices[i*stride+4]),ov=Float.intBitsToFloat(vertices[i*stride+5]);
                            float localU=(ou-old.getU0())/(old.getU1()-old.getU0()),localV=(ov-old.getV0())/(old.getV1()-old.getV0());
                            vertices[i*stride+4]=Float.floatToRawIntBits(sprite.getU(localU));
                            vertices[i*stride+5]=Float.floatToRawIntBits(sprite.getV(localV));
                        }
                        converted.add(emissive(new BakedQuad(vertices,-1,q.getDirection(),sprite,false,false)));
                    }
                    glow[sim][face]=List.copyOf(converted);
                }
            }
        }
        @Override public ModelData getModelData(BlockAndTintGetter level,BlockPos pos,BlockState state,ModelData data){return data.derive().with(POSITION,positionKey(pos.getX(),pos.getY(),pos.getZ())).build();}
        @Override public ChunkRenderTypeSet getRenderTypes(BlockState state,RandomSource random,ModelData data){return TYPES;}
        @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random,ModelData data,RenderType type){
            if(type!=RenderType.translucent())return base[side==null?6:side.ordinal()];
            if(side==null)return List.of();int key=data.has(POSITION)?data.get(POSITION):0;
            return glow[key][side.ordinal()];
        }
    }
    private LifeModels(){}
}
