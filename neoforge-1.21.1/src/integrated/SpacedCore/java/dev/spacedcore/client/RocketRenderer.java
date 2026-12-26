package dev.spacedcore.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.spacedcore.block.entity.RocketFuelTankBlockEntity;
import dev.spacedcore.rocket.RocketEntity;
import dev.spacedcore.rocket.RocketStructure;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.space.DynamicPlanetDimensionManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.BakedModel;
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

public final class RocketRenderer extends EntityRenderer<RocketEntity> {
    private final Map<RocketEntity, Snapshot> snapshots = new WeakHashMap<>();

    // The 8 px nozzle has a one-pixel rim around its 6 px opening.
    private static final float ION_RADIUS = 3.0F / 16;
    private static final float ION_EXIT_Y = 8.0F / 16 - 0.001F;

    // Keep the beam in local space so it follows both pitch and yaw during flight.
    private static void plume(com.mojang.blaze3d.vertex.VertexConsumer out, org.joml.Matrix4f matrix,
                              BlockPos engine, float radius, float endRadius, float length, int r, int g, int b, int a) {
        float x = engine.getX() + 0.5F, z = engine.getZ() + 0.5F, y = engine.getY() + ION_EXIT_Y;
        for (int i = 0; i < 4; i++) {
            int dx = i == 0 || i == 3 ? -1 : 1, dz = i < 2 ? -1 : 1;
            int nx = -dz, nz = dx;
            out.addVertex(matrix, x + dx * radius, y, z + dz * radius).setColor(r, g, b, a);
            out.addVertex(matrix, x + nx * radius, y, z + nz * radius).setColor(r, g, b, a);
            out.addVertex(matrix, x + nx * endRadius, y - length, z + nz * endRadius).setColor(r, g, b, 0);
            out.addVertex(matrix, x + dx * endRadius, y - length, z + dz * endRadius).setColor(r, g, b, 0);
        }
    }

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
            pose.pushPose();
            pose.translate(center.x, center.y, center.z);
            pose.mulPose(rocket.renderRotation(partialTick));
            pose.translate(-center.x, -center.y, -center.z);
        }
        // Switching shared buffers flushes them. Keep all glass in one sortable batch
        // after the hull and the contents of any tanks, regardless of scan order.
        snapshot.renderLayers(false, pose, buffers, random);
        for (BlockPos pos : snapshot.animatedCamos) {
            pose.pushPose();
            pose.translate(pos.getX(), pos.getY(), pos.getZ());
            dispatcher.renderSingleBlock(snapshot.getBlockState(pos), pose, buffers, light,
                    OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            pose.popPose();
        }
        for (BlockEntity entity : snapshot.entities.values()) {
            BlockPos pos = entity.getBlockPos();
            pose.pushPose();
            pose.translate(pos.getX(), pos.getY(), pos.getZ());
            renderBlockEntity(entity, partialTick, pose, buffers, light);
            pose.popPose();
        }
        snapshot.renderLayers(true, pose, buffers, random);
        if (rocket.ionPowered() && rocket.burning()) {
            var vertices = buffers.getBuffer(RenderType.lightning());
            var matrix = pose.last().pose();
            for (BlockPos engine : rocket.enginePositions()) {
                float time = rocket.tickCount + partialTick + engine.getX() * 3 + engine.getZ() * 7;
                float r = ION_RADIUS;
                float x = engine.getX() + 0.5F, z = engine.getZ() + 0.5F, y = engine.getY() + ION_EXIT_Y;
                vertices.addVertex(matrix, x - r, y, z - r).setColor(75, 218, 255, 234);
                vertices.addVertex(matrix, x + r, y, z - r).setColor(75, 218, 255, 234);
                vertices.addVertex(matrix, x + r, y, z + r).setColor(75, 218, 255, 234);
                vertices.addVertex(matrix, x - r, y, z + r).setColor(75, 218, 255, 234);
                float length = r * (9.6F + 0.56F * (float) Math.sin(time * 1.4F) + 0.35F * (float) Math.cos(time * 2.3F));
                plume(vertices, matrix, engine, r, r * 1.65F, length, 12, 141, 255, 76);
                plume(vertices, matrix, engine, r * 0.78F, r * 0.49F, length * 0.82F, 30, 210, 255, 140);
                plume(vertices, matrix, engine, r * 0.60F, r * 0.17F, length * 0.46F, 183, 249, 255, 214);
            }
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
        private record Surface(BlockPos pos, BlockState state, BakedModel model, ModelData data, long seed) {}
        private final Map<RenderType, List<Surface>> layers = new HashMap<>();
        private final List<BlockPos> animatedCamos = new ArrayList<>();
        private BlockPos origin;

        Snapshot(RocketEntity rocket) {
            level = rocket.level();
            origin = rocket.blockPosition();
            parts = rocket.parts();
            for (RocketStructure.Part part : parts) {
                BlockState displayedState = part.state();
                if (NFContent.isRocketTank(part.state())) {
                    displayedState = RocketFuelTankBlockEntity.readDisplayedState(
                            part.state(), part.blockEntityData(), level.holderLookup(Registries.BLOCK)
                    );
                    if (displayedState.getRenderShape() == RenderShape.ENTITYBLOCK_ANIMATED) {
                        animatedCamos.add(part.pos());
                    }
                }
                states.put(part.pos(), displayedState);
                if (!NFContent.isRocketTank(part.state()) && part.state().getBlock() instanceof EntityBlock block) {
                    BlockEntity entity = part.blockEntityData().isEmpty()
                            ? block.newBlockEntity(part.pos(), part.state())
                            : BlockEntity.loadStatic(part.pos(), part.state(), part.blockEntityData(), level.registryAccess());
                    if (entity != null) { entity.setLevel(level); entities.put(part.pos(), entity); }
                }
            }
            // Resolve connected textures only after every neighbour has its displayed state.
            // Renderer instances (and their snapshots) are replaced on resource reload.
            var dispatcher = Minecraft.getInstance().getBlockRenderer();
            RandomSource random = RandomSource.create(42);
            for (RocketStructure.Part part : parts) {
                BlockPos pos = part.pos();
                BlockState state = getBlockState(pos);
                if (state.getRenderShape() != RenderShape.MODEL) continue;
                BakedModel model = dispatcher.getBlockModel(state);
                ModelData data = model.getModelData(this, pos, state, ModelData.EMPTY);
                long seed = state.getSeed(pos);
                random.setSeed(seed);
                Surface surface = new Surface(pos, state, model, data, seed);
                for (RenderType type : model.getRenderTypes(state, random, data)) {
                    layers.computeIfAbsent(type, ignored -> new ArrayList<>()).add(surface);
                }
            }
        }

        void renderLayers(boolean sorted, PoseStack pose, MultiBufferSource buffers, RandomSource random) {
            var renderer = Minecraft.getInstance().getBlockRenderer().getModelRenderer();
            for (RenderType type : RenderType.chunkBufferLayers()) {
                List<Surface> batch = layers.get(type);
                if (batch == null || type.sortOnUpload() != sorted) continue;
                var vertices = buffers.getBuffer(RenderTypeHelper.getMovingBlockRenderType(type));
                for (Surface surface : batch) {
                    BlockPos pos = surface.pos();
                    pose.pushPose();
                    pose.translate(pos.getX(), pos.getY(), pos.getZ());
                    renderer.tesselateBlock(this, surface.model(), surface.state(), pos, pose, vertices,
                            true, random, surface.seed(), OverlayTexture.NO_OVERLAY, surface.data(), type);
                    pose.popPose();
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
