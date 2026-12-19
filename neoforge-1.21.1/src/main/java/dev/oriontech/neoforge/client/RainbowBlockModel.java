package dev.oriontech.neoforge.client;

import dev.oriontech.common.OrionTech;
import dev.oriontech.neoforge.registry.ModBlocks;
import dev.oriontech.neoforge.registry.ModSolidCasings;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

import java.util.List;

@EventBusSubscriber(modid=OrionTech.MOD_ID,value=Dist.CLIENT)
public final class RainbowBlockModel extends BakedModelWrapper<BakedModel> {
    private static ModelResourceLocation offsetModel(String name) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(OrionTech.MOD_ID,"block/"+name+"_offset"));
    }
    private static final ModelProperty<Boolean> SHIFTED=new ModelProperty<>();
    private static final ModelData ODD=ModelData.of(SHIFTED,true);
    private final BakedModel offset;

    private RainbowBlockModel(BakedModel base,BakedModel offset) {
        super(base);
        this.offset=offset;
    }

    @SubscribeEvent public static void register(ModelEvent.RegisterAdditional event) {
        event.register(offsetModel("rainbow_block"));
        for(var module:ModSolidCasings.CNC_MODULES)event.register(offsetModel(module.id()));
    }

    @SubscribeEvent public static void bake(ModelEvent.ModifyBakingResult event) {
        wrap(event,ModBlocks.RAINBOW_BLOCK.get());
        for(var module:ModSolidCasings.CNC_MODULES)wrap(event,module.block().get());
    }

    private static void wrap(ModelEvent.ModifyBakingResult event,Block block) {
        var id=BlockModelShaper.stateToModelLocation(block.defaultBlockState());
        var offset=event.getModels().get(offsetModel(id.id().getPath()));
        if(offset!=null)event.getModels().computeIfPresent(id,(key,base)->new RainbowBlockModel(base,offset));
    }

    @Override public ModelData getModelData(BlockAndTintGetter level,BlockPos pos,BlockState state,ModelData data) {
        // 한 주기가 두 블록이라 어느 축이든 ±1칸 이동하면 정확히 반 주기 차이가 난다.
        if(((pos.getX()^pos.getY()^pos.getZ())&1)==0)return super.getModelData(level,pos,state,data);
        // Fusion의 연결 정보도 실제로 그릴 모델에서 얻는다.
        var base=offset.getModelData(level,pos,state,data);
        return base==ModelData.EMPTY ? ODD : base.derive().with(SHIFTED,true).build();
    }

    @Override public List<BakedQuad> getQuads(BlockState state,Direction side,RandomSource random,ModelData data,RenderType layer) {
        return (data.has(SHIFTED)?offset:originalModel).getQuads(state,side,random,data,layer);
    }

    @Override public TextureAtlasSprite getParticleIcon(ModelData data) {
        return (data.has(SHIFTED)?offset:originalModel).getParticleIcon(data);
    }
}
