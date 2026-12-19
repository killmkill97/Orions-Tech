package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oriontech.neoforge.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = "orionstech", value = Dist.CLIENT)
public final class LaserPointerRenderer {
    private static final double RANGE = 64;
    private static final double BEAM_RADIUS = 0.012;
    private static final double SPOT_RADIUS = 1.0 / 16;

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vertices = null;
        for (Player player : mc.level.players()) {
            if (!player.isUsingItem() || !player.getItemInHand(player.getUsedItemHand()).is(ModItems.LASER_CORE.get())) continue;
            if (vertices == null) vertices = buffers.getBuffer(RenderType.debugQuads());
            drawPointer(event.getPoseStack().last(), vertices, event.getCamera().getPosition(), player,
                    event.getPartialTick().getGameTimeDeltaPartialTick(false));
        }
        if (vertices != null) buffers.endBatch(RenderType.debugQuads());
    }

    private static void drawPointer(PoseStack.Pose pose, VertexConsumer vertices, Vec3 camera, Player player, float partial) {
        Vec3 eye = player.getEyePosition(partial);
        Vec3 look = player.getViewVector(partial);
        BlockHitResult hit = player.level().clip(new ClipContext(eye, eye.add(look.scale(RANGE)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        Vec3 right = Vec3.directionFromRotation(0, player.getViewYRot(partial) + 90);
        HumanoidArm arm = player.getUsedItemHand() == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        Vec3 offset = look.scale(0.36).add(right.scale(arm == HumanoidArm.RIGHT ? 0.23 : -0.23))
                .subtract(right.cross(look).scale(0.24));
        Vec3 start = eye.subtract(camera).add(offset.scale(Math.min(1, eye.distanceTo(hit.getLocation()))));
        Vec3 end = hit.getLocation().subtract(camera);
        Vec3 axis = end.subtract(start);
        Vec3 width = axis.cross(start);
        if (width.lengthSqr() < 1.0e-10) width = axis.cross(right.cross(look));
        width = width.normalize().scale(BEAM_RADIUS);
        quad(pose, vertices, start.subtract(width), start.add(width), end.add(width), end.subtract(width), 0xFFFF2222);
        if (hit.getType() == HitResult.Type.BLOCK) drawSpot(pose, vertices, end, hit.getDirection());
    }

    private static void drawSpot(PoseStack.Pose pose, VertexConsumer vertices, Vec3 end, Direction face) {
        Vec3 normal = Vec3.atLowerCornerOf(face.getNormal());
        Vec3 center = end.add(normal.scale(0.002));
        Vec3 u = face.getAxis() == Direction.Axis.X ? new Vec3(0, SPOT_RADIUS, 0) : new Vec3(SPOT_RADIUS, 0, 0);
        Vec3 v = normal.cross(u);
        quad(pose, vertices, center.subtract(u).subtract(v), center.add(u).subtract(v),
                center.add(u).add(v), center.subtract(u).add(v), 0xFFFF3333);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer vertices, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
        vertices.addVertex(pose, (float)a.x, (float)a.y, (float)a.z).setColor(color);
        vertices.addVertex(pose, (float)b.x, (float)b.y, (float)b.z).setColor(color);
        vertices.addVertex(pose, (float)c.x, (float)c.y, (float)c.z).setColor(color);
        vertices.addVertex(pose, (float)d.x, (float)d.y, (float)d.z).setColor(color);
    }

    private LaserPointerRenderer() {}
}
