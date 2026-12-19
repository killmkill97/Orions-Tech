package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.oriontech.common.OrionTech;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import java.util.List;

/** RGB를 바꾸지 않고 정적 쿼드 알파만 변경한다. 블록 틴트는 알파를 전달하지 않는다. */
@EventBusSubscriber(modid=OrionTech.MOD_ID,bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class PolyethyleneModels {
    private static final net.minecraft.resources.ResourceLocation PORT=net.minecraft.resources.ResourceLocation.parse("neoforge:white");
    private PolyethyleneModels(){}
    @SubscribeEvent public static void bake(ModelEvent.ModifyBakingResult event){
        event.getModels().replaceAll((id,model)->id.id().getNamespace().equals(OrionTech.MOD_ID)
                &&id.id().getPath().startsWith("polyethylene_")?new TransparentModel(model):model);
    }
    public static final class TransparentModel extends BakedModelWrapper<BakedModel> {
        // Multipart models return a fresh list view even for the same geometry. Keep only
        // the last non-empty sequence, published together with its result to chunk workers.
        private volatile Snapshot last;
        private final List<BakedModel> passes=List.of(this);
        public TransparentModel(BakedModel original){super(original);}

        private record Snapshot(BakedQuad[] originals,List<BakedQuad> result) {
            boolean matches(List<BakedQuad> source,int size){
                if(originals.length!=size)return false;
                for(int i=0;i<size;i++)if(originals[i]!=source.get(i))return false;
                return true;
            }
        }

        private List<BakedQuad> transparent(List<BakedQuad> source){
            int size=source.size();
            if(size==0)return List.of();
            Snapshot cached=last;
            if(cached!=null&&cached.matches(source,size))return cached.result();

            BakedQuad[] originals=new BakedQuad[size];
            BakedQuad[] converted=new BakedQuad[size];
            for(int i=0;i<size;i++){
                originals[i]=source.get(i);
                converted[i]=transparentQuad(originals[i]);
            }
            List<BakedQuad> result=List.of(converted);
            last=new Snapshot(originals,result);
            return result;
        }

        private static BakedQuad transparentQuad(BakedQuad quad){
            // 색상 있는 입출력 마커(1/2)는 기존 표시를 유지한다.
            if(quad.getTintIndex()>0 || (quad.getSprite()!=null&&PORT.equals(quad.getSprite().contents().name())))return quad;
            int[] vertices=quad.getVertices().clone();
            int stride=vertices.length/4;
            for(int i=0;i<4;i++){
                int at=i*stride+3;
                int alpha=vertices[at]>>>24;
                vertices[at]=(vertices[at]&0xFFFFFF)|(((alpha+1)/2)<<24);
            }
            return new BakedQuad(vertices,quad.getTintIndex(),quad.getDirection(),quad.getSprite(),quad.isShade(),quad.hasAmbientOcclusion());
        }
        @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random){return transparent(originalModel.getQuads(state,side,random));}
        @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random,ModelData data,RenderType type){return transparent(originalModel.getQuads(state,side,random,data,type));}
        @Override public BakedModel applyTransform(ItemDisplayContext context,PoseStack poses,boolean left){originalModel.applyTransform(context,poses,left);return this;}
        @Override public List<BakedModel> getRenderPasses(ItemStack stack,boolean fabulous){return passes;}
    }
}
