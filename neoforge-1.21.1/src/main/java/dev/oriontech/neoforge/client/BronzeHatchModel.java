package dev.oriontech.neoforge.client;

import dev.kmutliblock.block.entity.CasingCamouflagedHatchBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.*;
import java.util.*;
import org.jetbrains.annotations.Nullable;

/** OT 이름의 청동 해치에도 기존 구조 카모를 연결하되 입출력 전면은 보존한다. */
public final class BronzeHatchModel extends BakedModelWrapper<BakedModel> {
    private record Casing(BlockState state,BakedModel model,ModelData data){}
    private static final ModelProperty<Casing> CASING=new ModelProperty<>();
    public BronzeHatchModel(BakedModel original){super(original);}
    @Override public ModelData getModelData(BlockAndTintGetter level,BlockPos pos,BlockState state,ModelData data){
        var original=super.getModelData(level,pos,state,data);Casing casing=null;
        var entity=level.getBlockEntity(pos);
        var skin=entity instanceof CasingCamouflagedHatchBlockEntity hatch?hatch.multiblockCasingState():
                entity instanceof dev.oriontech.neoforge.me.MeDeviceEntity device?device.multiblockCasingState():null;
        if(skin!=null&&skin.getBlock()!=state.getBlock()){
            var model=Minecraft.getInstance().getBlockRenderer().getBlockModel(skin);
            casing=new Casing(skin,model,model.getModelData(level,pos,skin,ModelData.EMPTY));
        }
        return original.derive().with(CASING,casing).build();
    }
    @Override public List<BakedQuad> getQuads(@Nullable BlockState state,@Nullable Direction side,RandomSource random,ModelData data,@Nullable RenderType renderType){
        var casing=data.get(CASING);if(casing==null)return super.getQuads(state,side,random,data,renderType);
        var quads=new ArrayList<BakedQuad>();
        if(renderType==null||casing.model.getRenderTypes(casing.state,random,casing.data).contains(renderType))
            quads.addAll(casing.model.getQuads(casing.state,side,random,casing.data,renderType));
        // solid 단계에서 알파 전면/입출력 표시를 그리면 투명 픽셀이 검은 사각형으로 나타난다.
        if(renderType==null||super.getRenderTypes(state,random,data).contains(renderType))
            for(var quad:super.getQuads(state,side,random,data,renderType)){
                var texture=quad.getSprite().contents().name().getPath();
                if(texture.startsWith("block/machine_front/")||texture.startsWith("block/me/"))quads.add(quad);
            }
        return quads;
    }
    @Override public ChunkRenderTypeSet getRenderTypes(BlockState state,RandomSource random,ModelData data){
        var casing=data.get(CASING);return casing==null?super.getRenderTypes(state,random,data):ChunkRenderTypeSet.union(super.getRenderTypes(state,random,data),casing.model.getRenderTypes(casing.state,random,casing.data));
    }
}
