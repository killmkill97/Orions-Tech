package dev.spacedcore.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.spacedcore.SpacedCore;
import dev.spacedcore.block.FluidPipeBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Client-only wrench overlay for pipe connection editing.
 *
 * <p>The layout mirrors Grid Engineering's wire-cutter overlay: center edits the viewed side,
 * corners edit the back side, and the border strips edit the face-relative sides.</p>
 */
@EventBusSubscriber(modid = SpacedCore.MOD_ID, value = Dist.CLIENT)
public final class FluidPipeWrenchOverlayRenderer {
    private static final TagKey<Item> WRENCHES = TagKey.create(
            Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "wrenches")
    );
    private static final ResourceLocation CONNECTION_TRUE =
            ResourceLocation.fromNamespaceAndPath("spaced_core", "textures/ux/wire_conection_true.png");
    private static final ResourceLocation CONNECTION_FALSE =
            ResourceLocation.fromNamespaceAndPath("spaced_core", "textures/ux/wire_conection_false.png");
    private static final double FACE_OFFSET = 0.515D;
    private static final double LINE_OFFSET = FACE_OFFSET + 0.001D;
    private static final double MAX_ICON_SIZE = 2.55D / FluidPipeBlock.CONNECTION_GRID_SIZE;
    private static final double ICON_REGION_SCALE = 0.82D;
    private static final int ICON_ALPHA = 220;
    private static final int LINE_ALPHA = 185;

    private FluidPipeWrenchOverlayRenderer() {
    }

    @SubscribeEvent
    public static void renderOverlay(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null
                || minecraft.level == null
                || minecraft.hitResult == null
                || !isHoldingWrench(player)
                || !(minecraft.hitResult instanceof BlockHitResult hitResult)
                || hitResult.getType() != HitResult.Type.BLOCK) {
            return;
        }

        Level level = minecraft.level;
        BlockPos pos = hitResult.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof FluidPipeBlock)) {
            return;
        }

        Vec3 camera = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();

        for (Direction face : Direction.values()) {
            FluidPipeBlock.FaceAxes axes = FluidPipeBlock.axes(face, player.getDirection());
            renderConnectionRegions(poseStack, buffers, camera, level, pos, axes);
            renderGridLines(poseStack, buffers, camera, pos, axes);
        }
    }

    private static boolean isHoldingWrench(Player player) {
        for (ItemStack stack : new ItemStack[]{player.getMainHandItem(), player.getOffhandItem()}) {
            if (stack.is(WRENCHES)) {
                return true;
            }
        }
        return false;
    }

    private static void renderConnectionRegions(
            PoseStack poseStack,
            MultiBufferSource buffers,
            Vec3 camera,
            Level level,
            BlockPos pos,
            FluidPipeBlock.FaceAxes axes
    ) {
        int grid = FluidPipeBlock.CONNECTION_GRID_SIZE;
        int start = FluidPipeBlock.CONNECTION_CENTER_START;
        int end = FluidPipeBlock.CONNECTION_CENTER_END;
        renderRegion(poseStack, buffers, camera, level, pos, axes, axes.back(), 0, 0, start, start);
        renderRegion(poseStack, buffers, camera, level, pos, axes, axes.back(), end, 0, grid, start);
        renderRegion(poseStack, buffers, camera, level, pos, axes, axes.back(), 0, end, start, grid);
        renderRegion(poseStack, buffers, camera, level, pos, axes, axes.back(), end, end, grid, grid);
        renderRegion(poseStack, buffers, camera, level, pos, axes, axes.up(), start, 0, end, start);
        renderRegion(poseStack, buffers, camera, level, pos, axes, axes.down(), start, end, end, grid);
        renderRegion(poseStack, buffers, camera, level, pos, axes, axes.left(), 0, start, start, end);
        renderRegion(poseStack, buffers, camera, level, pos, axes, axes.right(), end, start, grid, end);
        renderRegion(poseStack, buffers, camera, level, pos, axes, axes.front(), start, start, end, end);
    }

    private static void renderRegion(
            PoseStack poseStack,
            MultiBufferSource buffers,
            Vec3 camera,
            Level level,
            BlockPos pos,
            FluidPipeBlock.FaceAxes axes,
            Direction direction,
            int minColumn,
            int minRow,
            int maxColumn,
            int maxRow
    ) {
        ResourceLocation texture = FluidPipeBlock.isConnectionEnabledForWrenchUi(level, pos, direction)
                ? CONNECTION_TRUE
                : CONNECTION_FALSE;
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityTranslucent(texture));
        double grid = FluidPipeBlock.CONNECTION_GRID_SIZE;
        double regionMinX = minColumn / grid;
        double regionMaxX = maxColumn / grid;
        double regionTopY = 1.0D - minRow / grid;
        double regionBottomY = 1.0D - maxRow / grid;
        double regionWidth = regionMaxX - regionMinX;
        double regionHeight = regionTopY - regionBottomY;
        double iconSize = Math.min(Math.min(regionWidth, regionHeight) * ICON_REGION_SCALE, MAX_ICON_SIZE);
        double centerX = (regionMinX + regionMaxX) * 0.5D;
        double centerY = (regionBottomY + regionTopY) * 0.5D;
        double minX = centerX - iconSize * 0.5D;
        double maxX = centerX + iconSize * 0.5D;
        double topY = centerY + iconSize * 0.5D;
        double bottomY = centerY - iconSize * 0.5D;
        Vec3 bottomLeft = FluidPipeBlock.point(pos, axes, minX, bottomY, FACE_OFFSET).subtract(camera);
        Vec3 bottomRight = FluidPipeBlock.point(pos, axes, maxX, bottomY, FACE_OFFSET).subtract(camera);
        Vec3 topRight = FluidPipeBlock.point(pos, axes, maxX, topY, FACE_OFFSET).subtract(camera);
        Vec3 topLeft = FluidPipeBlock.point(pos, axes, minX, topY, FACE_OFFSET).subtract(camera);

        addTexturedVertex(poseStack, consumer, bottomLeft, 0.0F, 1.0F, axes.front());
        addTexturedVertex(poseStack, consumer, bottomRight, 1.0F, 1.0F, axes.front());
        addTexturedVertex(poseStack, consumer, topRight, 1.0F, 0.0F, axes.front());
        addTexturedVertex(poseStack, consumer, topLeft, 0.0F, 0.0F, axes.front());
    }

    private static void addTexturedVertex(
            PoseStack poseStack,
            VertexConsumer consumer,
            Vec3 position,
            float u,
            float v,
            Direction normal
    ) {
        consumer.addVertex(poseStack.last(), (float)position.x, (float)position.y, (float)position.z)
                .setColor(255, 255, 255, ICON_ALPHA)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(poseStack.last(), normal.getStepX(), normal.getStepY(), normal.getStepZ());
    }

    private static void renderGridLines(
            PoseStack poseStack,
            MultiBufferSource buffers,
            Vec3 camera,
            BlockPos pos,
            FluidPipeBlock.FaceAxes axes
    ) {
        VertexConsumer consumer = buffers.getBuffer(RenderType.lines());
        for (int index = 0; index <= FluidPipeBlock.CONNECTION_GRID_SIZE; index++) {
            if (!isVisibleBoundaryLine(index)) {
                continue;
            }
            double coordinate = index / (double)FluidPipeBlock.CONNECTION_GRID_SIZE;
            addLine(
                    poseStack,
                    consumer,
                    FluidPipeBlock.point(pos, axes, coordinate, 0.0D, LINE_OFFSET).subtract(camera),
                    FluidPipeBlock.point(pos, axes, coordinate, 1.0D, LINE_OFFSET).subtract(camera),
                    axes.front()
            );
            addLine(
                    poseStack,
                    consumer,
                    FluidPipeBlock.point(pos, axes, 0.0D, coordinate, LINE_OFFSET).subtract(camera),
                    FluidPipeBlock.point(pos, axes, 1.0D, coordinate, LINE_OFFSET).subtract(camera),
                    axes.front()
            );
        }
    }

    private static boolean isVisibleBoundaryLine(int index) {
        return index == 0
                || index == FluidPipeBlock.CONNECTION_CENTER_START
                || index == FluidPipeBlock.CONNECTION_CENTER_END
                || index == FluidPipeBlock.CONNECTION_GRID_SIZE;
    }

    private static void addLine(
            PoseStack poseStack,
            VertexConsumer consumer,
            Vec3 start,
            Vec3 end,
            Direction normal
    ) {
        addLineVertex(poseStack, consumer, start, normal);
        addLineVertex(poseStack, consumer, end, normal);
    }

    private static void addLineVertex(PoseStack poseStack, VertexConsumer consumer, Vec3 position, Direction normal) {
        consumer.addVertex(poseStack.last(), (float)position.x, (float)position.y, (float)position.z)
                .setColor(0, 0, 0, LINE_ALPHA)
                .setNormal(poseStack.last(), normal.getStepX(), normal.getStepY(), normal.getStepZ());
    }
}
