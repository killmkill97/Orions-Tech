package dev.kmutliblock.client;

import dev.kmutliblock.block.entity.CasingCamouflagedHatchBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

/** Replaces only the hatch casing, preserving the original animated front quads. */
public final class CasingCamouflageModel extends BakedModelWrapper<BakedModel> {
    /** A structure preview has no hatch block entities. */
    public interface Preview extends BlockAndTintGetter {
        BlockState casing();
    }
    private static final ModelProperty<Casing> CASING = new ModelProperty<>();

    CasingCamouflageModel(BakedModel original) { super(original); }

    /** Both the model and the color handler must use the same casing, even without a block entity. */
    public static @Nullable BlockState hatchCasing(BlockAndTintGetter level, BlockPos pos) {
        BlockState casing = level instanceof Preview preview ? preview.casing() : entityCasing(level.getBlockEntity(pos));
        return casing == null || casing.isAir() ? null : casing;
    }

    private static @Nullable BlockState entityCasing(@Nullable BlockEntity entity) {
        if (entity instanceof CasingCamouflagedHatchBlockEntity hatch) return hatch.multiblockCasingState();
        if (entity instanceof dev.oriontech.neoforge.me.MeDeviceEntity device) return device.multiblockCasingState();
        return null;
    }

    static BakedModel withCamouflagedNeighbors(BakedModel original) {
        return new BakedModelWrapper<BakedModel>(original) {
            @Override public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
                return super.getModelData(level instanceof CamoView ? level : new CamoView(level), pos, state, data);
            }
        };
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        ModelData original = super.getModelData(level, pos, state, data);
        Casing casing = null;
        BlockState casingState = hatchCasing(level, pos);
        if (casingState != null && casingState.getBlock() != state.getBlock()) {
            BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(casingState);
            casing = new Casing(casingState, model,
                    model.getModelData(new CamoView(level), pos, casingState, ModelData.EMPTY));
        }
        return original.derive().with(CASING, casing).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
            ModelData data, @Nullable RenderType renderType) {
        Casing casing = data.get(CASING);
        if (casing == null) return super.getQuads(state, side, random, data, renderType);
        List<BakedQuad> quads = new ArrayList<>();
        if (renderType == null || casing.model().getRenderTypes(casing.state(), random, casing.data()).contains(renderType)) {
            quads.addAll(casing.model().getQuads(casing.state(), side, random, casing.data(), renderType));
        }
        if (renderType != null && !super.getRenderTypes(state, random, data).contains(renderType)) return quads;
        for (BakedQuad quad : super.getQuads(state, side, random, data, renderType)) {
            String sprite = quad.getSprite().contents().name().getPath();
            if (sprite.equals("block/rotor_holder") || sprite.startsWith("block/machine_front/") || sprite.startsWith("block/laser_emitter") || sprite.startsWith("block/laser_receiver")) {
                quads.add(quad);
            }
        }
        return quads;
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        Casing casing = data.get(CASING);
        return casing == null ? super.getRenderTypes(state, random, data)
                : ChunkRenderTypeSet.union(super.getRenderTypes(state, random, data),
                        casing.model().getRenderTypes(casing.state(), random, casing.data()));
    }

    private record Casing(BlockState state, BakedModel model, ModelData data) { }

    private record CamoView(BlockAndTintGetter level) implements BlockAndTintGetter {
        @Override public BlockState getBlockState(BlockPos pos) {
            BlockState state = level.getBlockState(pos);
            if (!state.hasBlockEntity()) return state;
            if (state.is(dev.spacedcore.registry.NFContent.DATA_HATCH.get())) {
                return switch (state.getValue(dev.spacedcore.block.MachinePartStateProperties.MACHINE_SKIN)) {
                    case OBSERVATORY, CELESTIAL_CONTROL_TOWER ->
                            dev.spacedcore.registry.NFContent.ASTRONOMICAL_CASING.get().defaultBlockState();
                    default -> state;
                };
            }
            BlockState casing = entityCasing(level.getBlockEntity(pos));
            return casing == null ? state : casing;
        }
        @Override public BlockEntity getBlockEntity(BlockPos pos) { return level.getBlockEntity(pos); }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public int getHeight() { return level.getHeight(); }
        @Override public int getMinBuildHeight() { return level.getMinBuildHeight(); }
        @Override public float getShade(Direction direction, boolean shade) { return level.getShade(direction, shade); }
        @Override public LevelLightEngine getLightEngine() { return level.getLightEngine(); }
        @Override public int getBlockTint(BlockPos pos, ColorResolver resolver) { return level.getBlockTint(pos, resolver); }
        @Override public int getBrightness(LightLayer layer, BlockPos pos) { return level.getBrightness(layer, pos); }
        @Override public int getRawBrightness(BlockPos pos, int darken) { return level.getRawBrightness(pos, darken); }
    }
}
