package dev.spacedcore.client;

import dev.spacedcore.block.RocketFuelTankBlock;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

/** Bake the disguise into its normal chunk layer so glass shares the chunk's sorting and lighting. */
final class RocketFuelTankModel extends BakedModelWrapper<BakedModel> {
    private record Camo(BlockState state, BakedModel model, ModelData data, int hiddenFaces) {}
    private static final ModelProperty<Camo> CAMO = new ModelProperty<>();

    RocketFuelTankModel(BakedModel original) {
        super(original);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        BlockState displayed = RocketFuelTankBlock.appearance(level, pos, state);
        if (displayed.is(state.getBlock())) displayed = state.setValue(RocketFuelTankBlock.CAMO, false);
        if (displayed.getRenderShape() != RenderShape.MODEL) return ModelData.EMPTY;
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(displayed);
        ModelData connected = model.getModelData(level, pos, displayed, ModelData.EMPTY);
        int hidden = 0;
        for (Direction face : Direction.values()) {
            BlockPos next = pos.relative(face);
            BlockState neighbor = RocketFuelTankBlock.appearance(level, next, level.getBlockState(next));
            if (displayed.skipRendering(neighbor, face)) hidden |= 1 << face.ordinal();
        }
        return ModelData.builder().with(CAMO, new Camo(displayed, model, connected, hidden)).build();
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        Camo camo = data.get(CAMO);
        return camo == null ? ChunkRenderTypeSet.none() : camo.model.getRenderTypes(camo.state, random, camo.data);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction face, RandomSource random,
            ModelData data, @Nullable RenderType type) {
        Camo camo = data.get(CAMO);
        if (camo == null || face != null && (camo.hiddenFaces & (1 << face.ordinal())) != 0) return List.of();
        return camo.model.getQuads(camo.state, face, random, camo.data, type);
    }
}
