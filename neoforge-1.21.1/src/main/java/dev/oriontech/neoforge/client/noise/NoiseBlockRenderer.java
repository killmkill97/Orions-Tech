package dev.oriontech.neoforge.client.noise;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.oriontech.neoforge.registry.ModNoiseMaterials.NoiseBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

public final class NoiseBlockRenderer implements BlockEntityRenderer<NoiseBlockEntity> {
    private final String profile;
    private net.minecraft.client.resources.model.BakedModel cachedModel;
    private final java.util.List<java.util.List<net.minecraft.client.renderer.block.model.BakedQuad>> cachedFaces=new java.util.ArrayList<>();
    @Override public int getViewDistance(){
        return dev.oriontech.neoforge.material.NoiseSettings.SPEC.isLoaded()?dev.oriontech.neoforge.material.NoiseSettings.BLOCK_DISTANCE.get():256;
    }
    public NoiseBlockRenderer(BlockEntityRendererProvider.Context context){this(context,"magmatter");}
    public NoiseBlockRenderer(BlockEntityRendererProvider.Context context,String profile){this.profile=profile;}
    @Override public void render(NoiseBlockEntity entity,float partialTick,PoseStack poses,MultiBufferSource buffers,int light,int overlay){
        var state=entity.getBlockState();var model=Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        if(state.getBlock() instanceof dev.oriontech.neoforge.registry.ModNoiseMaterials.NoiseFrameBlock && entity.getLevel()!=null){
            var level=entity.getLevel();
            var pos=entity.getBlockPos();
            var data=model.getModelData(level,pos,state,net.neoforged.neoforge.client.model.data.ModelData.EMPTY);
            var consumer=buffers.getBuffer(ScreenNoise.type(profile));
            var random=RandomSource.create(42);
            for(var direction:Direction.values()){
                if(level.getBlockState(pos.relative(direction)).is(state.getBlock()))continue;
                random.setSeed(42);
                for(var quad:model.getQuads(state,direction,random,data,null))
                    consumer.putBulkData(poses.last(),quad,1,1,1,1,light,overlay);
            }
            random.setSeed(42);
            for(var quad:model.getQuads(state,null,random,data,null))
                consumer.putBulkData(poses.last(),quad,1,1,1,1,light,overlay);
            return;
        }
        // 같은 큐브를 블록마다 다시 추출하지 않는다. 모델 리로드로 참조가 바뀌면 갱신한다.
        if(model!=cachedModel){
            cachedFaces.clear();var random=RandomSource.create(42);
            for(var direction:Direction.values()){random.setSeed(42);cachedFaces.add(java.util.List.copyOf(model.getQuads(state,direction,random)));}
            random.setSeed(42);cachedFaces.add(java.util.List.copyOf(model.getQuads(state,null,random)));cachedModel=model;
        }
        var consumer=buffers.getBuffer(ScreenNoise.type(profile));
        for(var direction:Direction.values()){
            if(entity.getLevel()!=null&&entity.getLevel().getBlockState(entity.getBlockPos().relative(direction)).is(state.getBlock()))continue;
            for(var quad:cachedFaces.get(direction.ordinal()))consumer.putBulkData(poses.last(),quad,1,1,1,1,light,overlay);
        }
        for(var quad:cachedFaces.get(6))consumer.putBulkData(poses.last(),quad,1,1,1,1,light,overlay);
    }
}



