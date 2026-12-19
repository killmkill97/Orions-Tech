package dev.spacedcore.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.spacedcore.block.RocketFuelTankBlock;
import dev.spacedcore.block.entity.RocketFuelTankBlockEntity;
import dev.spacedcore.registry.NFContent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Replaces the fuel-tank model with its optional camo block model. */
public final class RocketFuelTankRenderer implements BlockEntityRenderer<RocketFuelTankBlockEntity> {
    public RocketFuelTankRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(
            RocketFuelTankBlockEntity tank,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            int packedOverlay
    ) {
        if (!tank.hasCamo()) {
            // Recover the vanilla model if an older/malformed save retained the
            // camo flag without a corresponding displayed state.
            BlockState base = tank.getBlockState();
            if (base.hasProperty(RocketFuelTankBlock.CAMO)
                    && base.getValue(RocketFuelTankBlock.CAMO)) {
                Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                        base.setValue(RocketFuelTankBlock.CAMO, false),
                        poseStack, bufferSource, packedLight, packedOverlay
                );
            }
            return;
        }
        Level level = tank.getLevel();
        BlockState displayed = tank.displayedState();
        if (level == null || displayed.getRenderShape() == RenderShape.INVISIBLE) {
            return;
        }
        var dispatcher = Minecraft.getInstance().getBlockRenderer();
        var model = dispatcher.getBlockModel(displayed);
        CamoView view = new CamoView(level);
        ModelData data = model.getModelData(view, tank.getBlockPos(), displayed, ModelData.EMPTY);
        // Supplying model data from a view that exposes neighbouring camo
        // blocks as their displayed states lets Fusion's connecting model
        // build the same joins as ordinary space-casing blocks.
        dispatcher.renderSingleBlock(
                displayed, poseStack, bufferSource, packedLight, packedOverlay, data, null
        );
    }

    /** World view used while rendering a camo block entity. */
    private static final class CamoView implements BlockAndTintGetter {
        private final Level level;

        private CamoView(Level level) {
            this.level = level;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            BlockState state = level.getBlockState(pos);
            if (state.is(NFContent.ROCKET_FUEL_TANK.get())
                    && level.getBlockEntity(pos) instanceof RocketFuelTankBlockEntity tank
                    && tank.hasCamo()) {
                return tank.displayedState();
            }
            return state;
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return level.getBlockEntity(pos);
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return level.getHeight();
        }

        @Override
        public int getMinBuildHeight() {
            return level.getMinBuildHeight();
        }

        @Override
        public float getShade(Direction direction, boolean shade) {
            return level.getShade(direction, shade);
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return level.getLightEngine();
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver resolver) {
            return level.getBlockTint(pos, resolver);
        }

        @Override
        public int getBrightness(LightLayer layer, BlockPos pos) {
            return level.getBrightness(layer, pos);
        }

        @Override
        public int getRawBrightness(BlockPos pos, int darken) {
            return level.getRawBrightness(pos, darken);
        }
    }
}
