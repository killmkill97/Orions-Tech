package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.vertex.*;
import dev.oriontech.neoforge.block.BlackHoleBlock;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import java.io.IOException;

public final class BlackHoleRenderer implements BlockEntityRenderer<BlackHoleBlock.Anchor> {
    private static final float HORIZON = 1.5F;
    private static final int SEGMENTS = 72;
    private static final int LATITUDES = 18;
    private static final float[] X = new float[SEGMENTS + 1], Z = new float[SEGMENTS + 1];
    private static final float[] LAT_RADIUS = new float[LATITUDES + 1], LAT_Y = new float[LATITUDES + 1];
    private static final float[] DISC_RADII = {2, 3.2F, BlackHoleBlock.DISC_RADIUS};
    private static final float[] DISC_HEIGHTS = {0, 0.12F, 0};
    static {
        for (int i = 0; i <= SEGMENTS; i++) {
            double angle = 2 * Math.PI * (i % SEGMENTS) / SEGMENTS;
            X[i] = (float)Math.cos(angle);
            Z[i] = (float)Math.sin(angle);
        }
        for (int i = 0; i <= LATITUDES; i++) {
            double angle = Math.PI * ((double)i / LATITUDES - 0.5);
            LAT_RADIUS[i] = HORIZON * (float)Math.cos(angle);
            LAT_Y[i] = HORIZON * (float)Math.sin(angle);
        }
    }

    private final EntityRenderDispatcher dispatcher;
    public BlackHoleRenderer(BlockEntityRendererProvider.Context context) { dispatcher = context.getEntityRenderer(); }
    @Override public int getViewDistance() { return 192; }
    @Override public boolean shouldRenderOffScreen(BlackHoleBlock.Anchor anchor) { return true; }
    @Override public AABB getRenderBoundingBox(BlackHoleBlock.Anchor anchor) {
        return new AABB(anchor.getBlockPos()).inflate(BlackHoleBlock.DISC_RADIUS);
    }

    @Override public void render(BlackHoleBlock.Anchor anchor, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, int overlay) {
        poses.pushPose();
        poses.translate(0.5, 0.5, 0.5);
        var pose = poses.last();
        var core = buffers.getBuffer(RenderType.debugQuads());
        for (int lat = 0; lat < LATITUDES; lat++) {
            for (int i = 0; i < SEGMENTS; i += 2) {
                sphereVertex(core, pose, lat, i);
                sphereVertex(core, pose, lat + 1, i);
                sphereVertex(core, pose, lat + 1, i + 2);
                sphereVertex(core, pose, lat, i + 2);
            }
        }
        var disc = buffers.getBuffer(Glow.DISC);
        for (int band = 0; band < DISC_RADII.length - 1; band++) {
            for (int i = 0; i < SEGMENTS; i++) {
                discVertex(disc, pose, band, i);
                discVertex(disc, pose, band, i + 1);
                discVertex(disc, pose, band + 1, i + 1);
                discVertex(disc, pose, band + 1, i);
            }
        }
        poses.mulPose(dispatcher.cameraOrientation());
        float rim = 2.6F;
        var face = poses.last();
        var halo = buffers.getBuffer(Glow.HALO);
        halo.addVertex(face, -rim, -rim, 0).setUv(-rim, -rim).setColor(-1);
        halo.addVertex(face, rim, -rim, 0).setUv(rim, -rim).setColor(-1);
        halo.addVertex(face, rim, rim, 0).setUv(rim, rim).setColor(-1);
        halo.addVertex(face, -rim, rim, 0).setUv(-rim, rim).setColor(-1);
        poses.popPose();
    }

    private static void sphereVertex(VertexConsumer out, PoseStack.Pose pose, int lat, int i) {
        out.addVertex(pose, LAT_RADIUS[lat] * X[i], LAT_Y[lat], LAT_RADIUS[lat] * Z[i]).setColor(0xFF000000);
    }
    private static void discVertex(VertexConsumer out, PoseStack.Pose pose, int band, int i) {
        float x = DISC_RADII[band] * X[i], z = DISC_RADII[band] * Z[i];
        out.addVertex(pose, x, DISC_HEIGHTS[band], z).setUv(x, z).setColor(0xFF000000);
    }

    public static void registerShader(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), ResourceLocation.parse("orionstech:black_hole"),
                DefaultVertexFormat.POSITION_TEX_COLOR), shader -> Glow.shader = shader);
    }

    private abstract static class Glow extends RenderType {
        private static ShaderInstance shader;
        private static final ShaderStateShard SHADER = new ShaderStateShard(() -> shader);
        private static final RenderType DISC = create("orionstech_black_hole_disc", DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS, 16384, false, true, CompositeState.builder()
                        .setShaderState(SHADER).setCullState(NO_CULL)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).createCompositeState(false));
        // The camera-facing halo adds light to visible pixels without occluding later geometry.
        private static final RenderType HALO = create("orionstech_black_hole_halo", DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS, 256, false, false, CompositeState.builder()
                        .setShaderState(SHADER).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE)
                        .setTransparencyState(LIGHTNING_TRANSPARENCY).createCompositeState(false));
        private Glow() { super("unused", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 256, false, false, () -> {}, () -> {}); }
    }
}
