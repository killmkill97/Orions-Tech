package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.registry.ModCnc;
import java.io.IOException;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Vector3f;

/** The CNC's optical centre is on the controller axis, 19 blocks behind its front. */
public final class CncRenderer implements BlockEntityRenderer<ApiMachineControllerBlockEntity> {
    private static final int DEPTH = 19;
    private static final float RADIUS = 15.25F;
    // Inward winding. The exit face also covers the view from inside the sphere.
    // Bits 0, 1, 2 select the positive end of the X, Y, Z axis respectively.
    static final int[] CORNERS = {
            0, 1, 3, 2,  4, 6, 7, 5,
            0, 2, 6, 4,  1, 5, 7, 3,
            0, 4, 5, 1,  2, 3, 7, 6
    };

    private static final Track[] TRACKS = java.util.Arrays.stream(CncSolarSystem.PLANETS)
            .map(Track::new).toArray(Track[]::new);
    private static final Vector3f ORIGIN = new Vector3f();

    public CncRenderer(BlockEntityRendererProvider.Context context) {}

    private static Direction back(ApiMachineControllerBlockEntity host) {
        return host.getBlockState().getValue(MachineControllerBlock.FACING).getOpposite();
    }

    @Override public boolean shouldRenderOffScreen(ApiMachineControllerBlockEntity host) { return true; }
    @Override public int getViewDistance() { return 192; }
    @Override public AABB getRenderBoundingBox(ApiMachineControllerBlockEntity host) {
        return new AABB(host.getBlockPos().relative(back(host), DEPTH)).inflate(RADIUS);
    }

    @Override public void render(ApiMachineControllerBlockEntity host, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay) {
        var level = host.getLevel();
        if (!host.isFormed() || level == null || Universe.shader == null || Universe.solar == null) return;
        var view = host.cncView();
        boolean solar = view == ModCnc.View.SOLAR_SYSTEM;
        if (!solar && Universe.galaxy == null) return;
        Direction back = back(host);
        double ticks = (double)level.getGameTime() + partialTick;
        pose.pushPose();
        pose.translate(.5 + DEPTH * back.getStepX(), .5, .5 + DEPTH * back.getStepZ());
        VertexConsumer out = buffers.getBuffer(Universe.TYPE);
        for (int corner : CORNERS) {
            int x = corner & 1, y = (corner >> 1) & 1, z = (corner >> 2) & 1;
            out.addVertex(pose.last(), (2*x-1)*RADIUS, (2*y-1)*RADIUS, (2*z-1)*RADIUS)
                    .setUv(RADIUS, solar ? 1 : 0).setColor(x*255, y*255, z*255, 255);
        }
        if (solar) {
            CncSolarSystem.update(ticks);
            solarSystem(buffers.getBuffer(Universe.OBJECTS), pose.last());
        } else {
            var scene = view == ModCnc.View.MILKY_WAY ? CncGalaxies.MILKY_WAY : CncGalaxies.LOCAL_GROUP;
            int scale = view == ModCnc.View.LOCAL_GROUP && host.cncMagnified() ? 6 : 1;
            scene.clouds(buffers.getBuffer(Universe.GALAXIES), pose.last(), ticks, scale);
            scene.stars(buffers.getBuffer(Universe.OBJECTS), pose.last(), ticks, scale);
        }
        pose.popPose();
    }

    private static void solarSystem(VertexConsumer out, PoseStack.Pose frame) {
        for (Track track : TRACKS) track.draw(out, frame);
        for (var body : CncSolarSystem.BELTS) {
            point(out, frame, body.position, body.radius, body.color, body.radius < CncSolarSystem.blocks(20) ? .53f : .76f);
        }
        point(out, frame, ORIGIN, CncSolarSystem.SUN_RADIUS, 0xffffb447, 2.4f);
        for (var body : CncSolarSystem.PLANETS) {
            float marker = body.radius > CncSolarSystem.blocks(20_000) ? 1.55f : 1.04f;
            point(out, frame, body.position, body.radius, 0xff000000 | body.color, marker);
        }
    }

    // UV magnitudes carry the physical radius and the point-spread width in pixels independently.
    static void point(VertexConsumer out, PoseStack.Pose frame, Vector3f p, float radius, int tint, float glow) {
        out.addVertex(frame,p.x,p.y,p.z).setUv(-radius,-glow).setColor(tint).setNormal(0,0,0);
        out.addVertex(frame,p.x,p.y,p.z).setUv( radius,-glow).setColor(tint).setNormal(0,0,0);
        out.addVertex(frame,p.x,p.y,p.z).setUv( radius, glow).setColor(tint).setNormal(0,0,0);
        out.addVertex(frame,p.x,p.y,p.z).setUv(-radius, glow).setColor(tint).setNormal(0,0,0);
    }

    /** Static ellipse samples. The vertex shader extrudes each segment in screen space. */
    private static final class Track {
        final Vector3f[] points, tangents;
        final int tint;

        Track(CncSolarSystem.Body body) {
            int count = body.a < 2 ? 64 : 160;
            points = new Vector3f[count];
            tangents = new Vector3f[count];
            tint = body.a < 2 ? 0x4db2cada : 0x4286b5df;
            for (int i=0; i<count; i++) {
                points[i] = new Vector3f();
                body.point(i * Math.PI * 2 / count, points[i]);
            }
            for (int i=0; i<count; i++) {
                tangents[i] = new Vector3f(points[(i+1)%count]).sub(points[(i+count-1)%count]).normalize();
            }
        }

        void draw(VertexConsumer out, PoseStack.Pose frame) {
            int prev = points.length-1;
            for (int i=0; i<points.length; i++) {
                edge(out,frame,prev,-1);
                edge(out,frame,prev,1);
                edge(out,frame,i,1);
                edge(out,frame,i,-1);
                prev = i;
            }
        }

        void edge(VertexConsumer out, PoseStack.Pose frame, int index, int side) {
            var p = points[index];
            var t = tangents[index];
            out.addVertex(frame,p.x,p.y,p.z).setUv(0,side).setColor(tint).setNormal(t.x,t.y,t.z);
        }
    }

    public static void registerShader(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                ResourceLocation.parse("orionstech:cnc_universe"), DefaultVertexFormat.POSITION_TEX_COLOR),
                shader -> Universe.shader = shader);
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                ResourceLocation.parse("orionstech:cnc_solar"), DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL),
                shader -> Universe.solar = shader);
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                ResourceLocation.parse("orionstech:cnc_galaxy"), DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL),
                shader -> Universe.galaxy = shader);
    }

    private abstract static class Universe extends RenderType {
        private static ShaderInstance shader, solar, galaxy;
        private static final RenderType GALAXIES = create("orionstech_cnc_galaxy",
                DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, VertexFormat.Mode.QUADS, 32768, false, false,
                CompositeState.builder().setShaderState(new ShaderStateShard(() -> galaxy))
                        .setTransparencyState(LIGHTNING_TRANSPARENCY).setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));
        private static final RenderType OBJECTS = create("orionstech_cnc_solar",
                DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, VertexFormat.Mode.QUADS, 393216, false, false,
                CompositeState.builder().setShaderState(new ShaderStateShard(() -> solar))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL).createCompositeState(false));
        private static final RenderType TYPE = create("orionstech_cnc_universe", DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS, 1024, false, false, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader)).createCompositeState(false));
        private Universe() {
            super("unused", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1024, false, false, () -> {}, () -> {});
        }
    }
}
