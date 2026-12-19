package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.kmutliblock.block.entity.EnergyOutputHatchBlockEntity;
import dev.oriontech.neoforge.laser.BeamDisplay;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

public final class LaserPowerRenderer<T extends BlockEntity & BeamDisplay.Owner> implements BlockEntityRenderer<T> {
    private static final Direction[] FACES = Direction.values();

    private boolean optical(T node) {
        if (node instanceof dev.kmutliblock.block.entity.EnergyInputHatchBlockEntity input) return input.isCollector();
        return !(node instanceof EnergyOutputHatchBlockEntity hatch) || hatch.isLaserOutput();
    }
    @Override public boolean shouldRenderOffScreen(T node) { return optical(node); }
    @Override public int getViewDistance() { return 320; }
    @Override public AABB getRenderBoundingBox(T node) {
        AABB result = new AABB(node.getBlockPos());
        if (optical(node)) for (Direction face : FACES) {
            int length = node.beams().distance(face);
            if (length > 0) result = result.minmax(new AABB(node.getBlockPos().relative(face,length)));
        }
        return result;
    }
    @Override public void render(T node, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!optical(node)) return;
        for (Direction face : FACES) {
            int length = node.beams().distance(face);
            float end = node.beams().endsAtCenter(face) ? length : length - 0.5f;
            if (end <= 0.5f) continue;
            int tint = switch (node.beams().tier(face)) {
                case 2 -> 0xFFAA00;
                case 3 -> 0xAA00AA;
                case 4 -> 0x5555FF;
                default -> 0xFF55FF;
            };
            pose.pushPose();
            pose.translate(0.5, 0.5, 0.5);
            pose.mulPose(face.getRotation());
            var vertices = buffers.getBuffer(RenderType.lightning());
            prism(pose.last(),vertices,end,0.065f,0x60000000 | tint);
            prism(pose.last(),vertices,end,0.025f,0xE0FFFFFF);
            pose.popPose();
        }
    }
    private static void prism(PoseStack.Pose pose, VertexConsumer vertices, float end, float r, int color) {
        for (int i = 0; i < 4; i++) {
            float x = i < 2 ? -r : r, z = (i == 0 || i == 3) ? -r : r;
            int j = (i + 1) % 4;
            float nx = j < 2 ? -r : r, nz = (j == 0 || j == 3) ? -r : r;
            vertices.addVertex(pose,x,0.5f,z).setColor(color);
            vertices.addVertex(pose,nx,0.5f,nz).setColor(color);
            vertices.addVertex(pose,nx,end,nz).setColor(color);
            vertices.addVertex(pose,x,end,z).setColor(color);
        }
    }
}
