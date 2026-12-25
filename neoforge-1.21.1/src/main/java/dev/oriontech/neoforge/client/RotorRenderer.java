package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.oriontech.neoforge.turbine.LargeRotorItem;
import dev.oriontech.neoforge.turbine.RotorHolderBlock;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

public final class RotorRenderer implements BlockEntityRenderer<RotorHolderBlock.Entity> {
    private static final RenderType STANDALONE = layer("large_rotor");
    private static final RenderType BLADES = layer("large_gas_turbine_rotor");
    private static final Housing EV = new Housing(1);
    private static final Housing IV = new Housing(2);
    private static final Housing LUV = new Housing(3);
    private static final int FRAMES = 3;
    private static final float DIAMETER = 2.0F;
    private static final double START_RATE = 1.0 / 20;
    private final WeakHashMap<RotorHolderBlock.Entity, Motion> motions = new WeakHashMap<>();

    private static RenderType layer(String name) {
        return RenderType.entityCutout(ResourceLocation.parse("orionstech:textures/block/" + name + ".png"));
    }

    private record Housing(RenderType back, RenderType front) {
        Housing(int index) {
            this(layer("large_gas_turbine_rotor_back" + index), layer("large_gas_turbine_rotor_front" + index));
        }
    }

    private static final class Motion {
        double last;
        double frame;
        float degrees;

        double elapsed(double time) {
            double ticks = Math.clamp(time - last, 0, 2);
            last = time;
            return ticks;
        }
    }

    public RotorRenderer(BlockEntityRendererProvider.Context context) {}

    @Override public AABB getRenderBoundingBox(RotorHolderBlock.Entity holder) {
        return new AABB(holder.getBlockPos()).inflate((DIAMETER - 1) / 2);
    }

    @Override public void render(RotorHolderBlock.Entity holder, float partial, PoseStack pose,
                                 MultiBufferSource buffers, int light, int overlay) {
        var state = holder.getBlockState();
        if (holder.getLevel() == null || !(state.getBlock() instanceof RotorHolderBlock block)) return;
        var rotor = state.getValue(RotorHolderBlock.ROTOR);
        boolean formed = holder.multiblockCasingState() != null;
        boolean installed = rotor != LargeRotorItem.Material.EMPTY;
        if (!installed) {
            motions.remove(holder);
            if (!formed) return;
        }

        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        var facing = state.getValue(RotorHolderBlock.FACING);
        pose.mulPose(facing.getRotation());
        // The opaque holder itself has no skylight. Sample the air in front of its exposed face.
        light = LevelRenderer.getLightColor(holder.getLevel(), holder.getBlockPos().relative(facing));
        double time = (double) holder.getLevel().getGameTime() + partial;
        if (formed) {
            var housing = switch (block.tier) {
                case IV -> IV;
                case LUV -> LUV;
                default -> EV;
            };
            quad(buffers.getBuffer(housing.back()), pose.last(), DIAMETER, 0.503F, 0, 1, -1, light, overlay);
            if (installed) {
                var motion = motions.computeIfAbsent(holder, key -> new Motion());
                double ticks = motion.elapsed(time);
                if (holder.rpm() > 0) {
                    double speed = Math.min(1, (double) holder.rpm() / Math.max(1, holder.rpmLimit()));
                    motion.frame = (motion.frame + ticks * (START_RATE + (1 - START_RATE) * speed)) % FRAMES;
                }
                // Select a frame per holder; atlas animation would lock every turbine to the same speed.
                int frame = (int) motion.frame;
                quad(buffers.getBuffer(BLADES), pose.last(), DIAMETER, 0.506F, (float) frame / FRAMES,
                        (float) (frame + 1) / FRAMES, rotor.tint, light, overlay);
            }
            quad(buffers.getBuffer(housing.front()), pose.last(), DIAMETER, 0.509F, 0, 1, -1, light, overlay);
        } else {
            var motion = motions.computeIfAbsent(holder, key -> new Motion());
            motion.degrees = (float) ((motion.degrees + motion.elapsed(time) * 0.3 * Math.min(240, holder.rpm())) % 360);
            pose.mulPose(Axis.YP.rotationDegrees(motion.degrees));
            quad(buffers.getBuffer(STANDALONE), pose.last(), 1, 0.503F, 0, 1, rotor.tint, light, overlay);
        }
        pose.popPose();
    }

    private static void quad(VertexConsumer out, PoseStack.Pose pose, float size, float depth, float v0, float v1,
                             int tint, int light, int overlay) {
        float r = size * 0.5F;
        vertex(out, pose, -r, depth, -r, 0, v0, tint, light, overlay);
        vertex(out, pose, -r, depth,  r, 0, v1, tint, light, overlay);
        vertex(out, pose,  r, depth,  r, 1, v1, tint, light, overlay);
        vertex(out, pose,  r, depth, -r, 1, v0, tint, light, overlay);
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, float x, float y, float z, float u, float v,
                               int tint, int light, int overlay) {
        out.addVertex(pose, x, y, z).setColor(0xFF000000 | tint).setUv(u, v)
                .setOverlay(overlay).setLight(light).setNormal(pose, 0, 1, 0);
    }
}
