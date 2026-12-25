package dev.oriontech.neoforge.drone;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import static dev.oriontech.neoforge.drone.DronePort.Phase.*;

/** Local docking animations only. The cruise portion has no world entity or chunk ticket. */
public final class DroneRenderer implements BlockEntityRenderer<ApiMachineControllerBlockEntity> {
    private static final ResourceLocation TEXTURE = ResourceLocation.parse("orionstech:textures/entity/drone.png");
    private final DroneModel model;

    public DroneRenderer(BlockEntityRendererProvider.Context context) {
        model = new DroneModel(context.bakeLayer(DroneModel.LAYER));
    }
    @Override public boolean shouldRenderOffScreen(ApiMachineControllerBlockEntity controller) { return true; }
    @Override public AABB getRenderBoundingBox(ApiMachineControllerBlockEntity controller) {
        return new AABB(controller.getBlockPos()).inflate(25, 16, 25);
    }
    @Override public int getViewDistance() { return 128; }

    @Override public void render(ApiMachineControllerBlockEntity host, float partial, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay) {
        var port = host.drone;
        if (port == null || !host.isFormed() || host.getLevel() == null) return;
        // The controller itself is opaque. Sample the open air above the landing surface.
        light = LevelRenderer.getLightColor(host.getLevel(), host.getBlockPos().relative(port.facing().getOpposite()).above());
        draw(port, port.local, false, partial, pose, buffers, light);
        draw(port, port.incoming, true, partial, pose, buffers, light);
    }

    private static float ease(float t) {
        t = Math.clamp(t, 0f, 1f);
        return t*t*(3-2*t);
    }
    static float boxOpacity(DronePort.View view, long now, float partial, long changedAt) {
        boolean loaded = view.items() > 0 || view.fluid() > 0 || view.shipment() > 0;
        return switch (view.phase()) {
            case LIFT -> loaded ? ease((now - changedAt + partial) / 20f) : 0;
            case OUTBOUND, LAND, UNLOAD -> loaded ? 1 : 0;
            case RETURN_LIFT -> loaded ? 1 : 1 - ease((now - changedAt + partial) / 20f);
            case INBOUND, DOCK -> loaded ? 1 : 0;
            default -> 0;
        };
    }

    private void draw(DronePort port, DronePort.View view, boolean visitor, float partial, PoseStack pose,
            MultiBufferSource buffers, int light) {
        var phase = view.phase();
        if (visitor ? phase != LAND && phase != UNLOAD && phase != RETURN_LIFT
                : phase != CHARGE && phase != IDLE && phase != LIFT && phase != DOCK) return;
        boolean flight = phase == LIFT || phase == DOCK || phase == LAND || phase == RETURN_LIFT;
        boolean landing = phase == DOCK || phase == LAND;
        long now = port.owner.getLevel().getGameTime();
        float ticks = (float)view.progress(now, partial);
        float progress = flight ? ticks / view.duration() : 0;
        float t = landing ? 1 - progress : progress;
        float climb = ease((t-.06f)/.75f);
        float forward = Math.max(0, (t-.45f)/.55f);
        float distance = 19 * forward * forward;
        int alpha = Math.round(255 * (1 - ease((t-.78f)/.22f)));
        if (alpha == 0) return;
        var facing = port.facing();
        var right = facing.getClockWise();
        double x = .5 - (visitor ? 2.5 : .5)*right.getStepX() - 1.5*facing.getStepX();
        double z = .5 - (visitor ? 2.5 : .5)*right.getStepZ() - 1.5*facing.getStepZ();
        double dx = facing.getStepX(), dz = facing.getStepZ();
        if (port.peer != null) {
            double vx = port.peer.getX()-port.pos().getX(), vz = port.peer.getZ()-port.pos().getZ();
            double len = Math.hypot(vx,vz);
            if (len > 0) { dx = vx/len; dz = vz/len; }
        }
        pose.pushPose();
        pose.translate(x+dx*distance, 1.002+climb*10+forward*3, z+dz*distance);
        float parked = (float)Math.atan2(facing.getStepX(), facing.getStepZ());
        float yaw = (float)Math.atan2(dx, dz);
        float turn = (float)Math.atan2(Math.sin(yaw-parked), Math.cos(yaw-parked));
        pose.mulPose(Axis.YP.rotation(parked + turn * ease((t-.18f)/.35f)));
        pose.mulPose(Axis.XP.rotationDegrees(14 * ease(forward*2)));
        // Blockbench's origin is 24 model pixels above the skids, with -Z facing forward.
        pose.scale(1, -1, -1);
        pose.translate(0, -1.5, 0);
        model.poseRotors(ticks, flight ? view.duration() : 0, landing);
        int boxAlpha = Math.round(alpha * boxOpacity(view, now, partial, visitor ? port.unloadedAt : port.loadedAt));
        var box = model.root().getChild("box");
        // Batch a fully loaded box with the airframe. Only the fading box needs a separate pass.
        box.visible = boxAlpha == alpha;
        var type = alpha == 255 ? RenderType.entityCutoutNoCull(TEXTURE) : RenderType.entityTranslucent(TEXTURE);
        model.renderToBuffer(pose, buffers.getBuffer(type), light, OverlayTexture.NO_OVERLAY, alpha << 24 | 0xFFFFFF);
        if (boxAlpha > 0 && boxAlpha < alpha) {
            box.visible = true;
            box.render(pose, buffers.getBuffer(RenderType.entityTranslucentCull(TEXTURE)), light,
                    OverlayTexture.NO_OVERLAY, boxAlpha << 24 | 0xFFFFFF);
        }
        pose.popPose();
    }
}
