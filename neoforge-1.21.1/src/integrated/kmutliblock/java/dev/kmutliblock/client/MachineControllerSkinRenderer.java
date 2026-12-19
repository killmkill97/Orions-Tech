package dev.kmutliblock.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

/** Renders optional per-definition front and casing textures over the static controller model. */
public final class MachineControllerSkinRenderer implements BlockEntityRenderer<ApiMachineControllerBlockEntity> {
    private static final float BASE_EPSILON = 0.001F;
    private static final float FRONT_EPSILON = 0.003F;
    private static final ResourceLocation DEFAULT_FRONT = ResourceLocation.fromNamespaceAndPath(
            "orionstech", "block/machine_front/default");
    private static final ResourceLocation DEFAULT_FRONT_ACTIVE = ResourceLocation.fromNamespaceAndPath(
            "orionstech", "block/machine_front/default_active");

    public MachineControllerSkinRenderer(BlockEntityRendererProvider.Context context) { }

    @Override
    public void render(ApiMachineControllerBlockEntity controller, float partialTick, PoseStack poseStack,
            net.minecraft.client.renderer.MultiBufferSource buffers, int packedLight, int packedOverlay) {
        ResourceLocation base = controller.machineBaseTexture();
        ResourceLocation front = controller.machineFrontTexture();
        if (base == null && front == null) return;

        if (base != null) drawCube(base, poseStack, buffers, packedLight, packedOverlay);
        if (front != null || base != null) {
            if (front == null) {
                boolean active = controller.getBlockState().hasProperty(MachineControllerBlock.ACTIVE)
                        && controller.getBlockState().getValue(MachineControllerBlock.ACTIVE);
                front = active ? DEFAULT_FRONT_ACTIVE : DEFAULT_FRONT;
            }
            Direction facing = controller.getBlockState().getValue(MachineControllerBlock.FACING);
            drawFront(front, facing, poseStack, buffers, packedLight, packedOverlay);
        }
    }

    private static void drawCube(ResourceLocation texture, PoseStack poseStack,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light, int overlay) {
        float min = -BASE_EPSILON;
        float max = 1.0F + BASE_EPSILON;
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
        PoseStack.Pose pose = poseStack.last();
        // North, south, west, east, bottom, and top faces, each with a full-texture UV square.
        quad(consumer, pose, min, min, min, max, min, min, max, max, min, min, max, min, 0, 0, -1, light, overlay);
        quad(consumer, pose, max, min, max, min, min, max, min, max, max, max, max, max, 0, 0, 1, light, overlay);
        quad(consumer, pose, min, min, max, min, min, min, min, max, min, min, max, max, -1, 0, 0, light, overlay);
        quad(consumer, pose, max, min, min, max, min, max, max, max, max, max, max, min, 1, 0, 0, light, overlay);
        quad(consumer, pose, min, min, max, max, min, max, max, min, min, min, min, min, 0, -1, 0, light, overlay);
        quad(consumer, pose, min, max, min, max, max, min, max, max, max, min, max, max, 0, 1, 0, light, overlay);
    }

    private static void drawFront(ResourceLocation texture, Direction facing, PoseStack poseStack,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light, int overlay) {
        float min = -FRONT_EPSILON;
        float max = 1.0F + FRONT_EPSILON;
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
        PoseStack.Pose pose = poseStack.last();
        switch (facing) {
            case NORTH -> quad(consumer, pose, min, min, min, max, min, min, max, max, min, min, max, min, 0, 0, -1, light, overlay);
            case SOUTH -> quad(consumer, pose, max, min, max, min, min, max, min, max, max, max, max, max, 0, 0, 1, light, overlay);
            case WEST -> quad(consumer, pose, min, min, max, min, min, min, min, max, min, min, max, max, -1, 0, 0, light, overlay);
            case EAST -> quad(consumer, pose, max, min, min, max, min, max, max, max, max, max, max, min, 1, 0, 0, light, overlay);
            default -> { }
        }
    }

    private static void quad(VertexConsumer consumer, PoseStack.Pose pose,
            float x1, float y1, float z1, float x2, float y2, float z2,
            float x3, float y3, float z3, float x4, float y4, float z4,
            float nx, float ny, float nz, int light, int overlay) {
        vertex(consumer, pose, x1, y1, z1, 0, 1, nx, ny, nz, light, overlay);
        vertex(consumer, pose, x2, y2, z2, 1, 1, nx, ny, nz, light, overlay);
        vertex(consumer, pose, x3, y3, z3, 1, 0, nx, ny, nz, light, overlay);
        vertex(consumer, pose, x4, y4, z4, 0, 0, nx, ny, nz, light, overlay);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose,
            float x, float y, float z, float u, float v, float nx, float ny, float nz,
            int light, int overlay) {
        consumer.addVertex(pose, x, y, z)
                .setColor(255, 255, 255, 255)
                .setUv(u, v)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }
}
