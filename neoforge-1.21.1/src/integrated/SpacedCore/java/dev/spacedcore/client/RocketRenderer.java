package dev.spacedcore.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.spacedcore.block.entity.RocketFuelTankBlockEntity;
import dev.spacedcore.rocket.RocketEntity;
import dev.spacedcore.rocket.RocketStructure;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.space.DynamicPlanetDimensionManager;
import dev.spacedcore.space.SpaceTravelTrajectory;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class RocketRenderer extends EntityRenderer<RocketEntity> {
    private final Map<RocketEntity, Snapshot> snapshots = new WeakHashMap<>();

    public RocketRenderer(EntityRendererProvider.Context context) { super(context); shadowRadius = 0; }

    @Override
    public void render(RocketEntity rocket, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        if (rocket.satelliteHidden()) return;
        Snapshot snapshot = snapshots.get(rocket);
        if (snapshot == null || snapshot.parts != rocket.parts()) {
            snapshot = new Snapshot(rocket);
            snapshots.put(rocket, snapshot);
        }
        snapshot.origin = rocket.blockPosition();
        var dispatcher = Minecraft.getInstance().getBlockRenderer();
        RandomSource random = RandomSource.create(42);
        boolean spaceTravel = rocket.level().dimension().equals(DynamicPlanetDimensionManager.spaceTravelDimensionKey());
        boolean rotateRocket = spaceTravel || rocket.guidedFlight() && rocket.flying();
        if (rotateRocket) {
            Vec3 center = rocket.renderCenter();
            Vec3 direction = rocket.renderDirection();
            if (spaceTravel) {
                direction = SpaceTravelTrajectory.routeDirection(
                        rocket.spaceTravelRoute().orElse(null),
                        rocket.level().getGameTime(),
                        partialTick
                );
            }
            pose.pushPose();
            pose.translate(center.x, center.y, center.z);
            pose.mulPose(new Quaternionf().rotationTo(
                    new Vector3f(0.0F, 1.0F, 0.0F),
                    new Vector3f((float) direction.x, (float) direction.y, (float) direction.z)
            ));
            pose.translate(-center.x, -center.y, -center.z);
        }
        for (RocketStructure.Part part : rocket.parts()) {
            pose.pushPose();
            pose.translate(part.pos().getX(), part.pos().getY(), part.pos().getZ());
            BlockState renderState = snapshot.getBlockState(part.pos());
            if (renderState.getRenderShape() == RenderShape.MODEL) {
                var model = dispatcher.getBlockModel(renderState);
                ModelData data = model.getModelData(snapshot, part.pos(), renderState, ModelData.EMPTY);
                for (var type : model.getRenderTypes(renderState, random, data)) {
                    dispatcher.getModelRenderer().tesselateBlock(snapshot, model, renderState, part.pos(), pose,
                            buffers.getBuffer(RenderTypeHelper.getMovingBlockRenderType(type)), true, random,
                            renderState.getSeed(part.pos()), OverlayTexture.NO_OVERLAY, data, type);
                }
            } else if (part.state().is(NFContent.ROCKET_FUEL_TANK.get())
                    && renderState.getRenderShape() == RenderShape.ENTITYBLOCK_ANIMATED) {
                dispatcher.renderSingleBlock(
                        renderState, pose, buffers, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null
                );
            }
            BlockEntity blockEntity = snapshot.getBlockEntity(part.pos());
            // Fuel tanks are rendered from their displayed state above.  The
            // block-entity renderer has no access to the complete virtual
            // rocket neighbour map and would otherwise draw the camo block a
            // second time without connected-texture data.
            if (blockEntity != null && !(blockEntity instanceof RocketFuelTankBlockEntity)) {
                renderBlockEntity(blockEntity, partialTick, pose, buffers, light);
            }
            pose.popPose();
        }
        if (rotateRocket) pose.popPose();
        super.render(rocket, yaw, partialTick, pose, buffers, light);
    }

    private <T extends BlockEntity> void renderBlockEntity(T blockEntity, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        BlockEntityRenderer<T> renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(blockEntity);
        if (renderer != null) renderer.render(blockEntity, partialTick, pose, buffers, light, OverlayTexture.NO_OVERLAY);
    }

    @Override
    public ResourceLocation getTextureLocation(RocketEntity entity) { return TextureAtlas.LOCATION_BLOCKS; }

    /** Local block access preserves neighbor-dependent models and connected textures after assembly. */
    private static final class Snapshot implements BlockAndTintGetter {
        private final Level level;
        private final List<RocketStructure.Part> parts;
        private final Map<BlockPos, BlockState> states = new HashMap<>();
        private final Map<BlockPos, BlockEntity> entities = new HashMap<>();
        private BlockPos origin;

        Snapshot(RocketEntity rocket) {
            level = rocket.level();
            origin = rocket.blockPosition();
            parts = rocket.parts();
            for (RocketStructure.Part part : parts) {
                BlockState displayedState = part.state();
                if (part.state().is(NFContent.ROCKET_FUEL_TANK.get())) {
                    displayedState = RocketFuelTankBlockEntity.readDisplayedState(
                            part.state(), part.blockEntityData(), level.holderLookup(Registries.BLOCK)
                    );
                }
                states.put(part.pos(), displayedState);
                if (part.state().getBlock() instanceof EntityBlock block) {
                    BlockEntity entity = part.blockEntityData().isEmpty()
                            ? block.newBlockEntity(part.pos(), part.state())
                            : BlockEntity.loadStatic(part.pos(), part.state(), part.blockEntityData(), level.registryAccess());
                    if (entity != null) { entity.setLevel(level); entities.put(part.pos(), entity); }
                }
            }
        }
        @Override public BlockState getBlockState(BlockPos pos) { return states.getOrDefault(pos, Blocks.AIR.defaultBlockState()); }
        @Override public BlockEntity getBlockEntity(BlockPos pos) { return entities.get(pos); }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public int getHeight() { return level.getHeight(); }
        @Override public int getMinBuildHeight() { return level.getMinBuildHeight(); }
        @Override public float getShade(Direction direction, boolean shade) { return level.getShade(direction, shade); }
        @Override public LevelLightEngine getLightEngine() { return level.getLightEngine(); }
        @Override public int getBlockTint(BlockPos pos, ColorResolver resolver) { return level.getBlockTint(pos.offset(origin), resolver); }
        @Override public int getBrightness(LightLayer layer, BlockPos pos) { return level.getBrightness(layer, pos.offset(origin)); }
        @Override public int getRawBrightness(BlockPos pos, int darken) { return level.getRawBrightness(pos.offset(origin), darken); }
    }
}
