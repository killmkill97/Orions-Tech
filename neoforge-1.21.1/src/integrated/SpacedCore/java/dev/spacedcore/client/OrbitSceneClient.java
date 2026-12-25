package dev.spacedcore.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.spacedcore.SpacedCore;
import dev.spacedcore.network.OrbitScenePayload;
import dev.spacedcore.network.OrbitScenePayload.Kind;
import dev.spacedcore.rocket.RocketEntity;
import dev.spacedcore.space.DynamicPlanetDimensionManager;
import dev.spacedcore.space.SpaceTravelTrajectory;
import java.util.ArrayDeque;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** Keeps the station separate from client chunks. A virtual station can never be picked or interacted with. */
@EventBusSubscriber(modid = SpacedCore.MOD_ID, value = Dist.CLIENT)
public final class OrbitSceneClient {
    private static final ArrayDeque<Light> LIGHTS = new ArrayDeque<>();
    private static UUID flight;
    private static StationView departure, destination;
    private static long lastSeen;
    private record Light(ResourceLocation level, Vec3 origin, boolean arriving, long tick) {}

    private OrbitSceneClient() {}

    public static void receive(OrbitScenePayload part) {
        var mc = Minecraft.getInstance();
        if (part.kind() == Kind.BEACON) {
            if (mc.level != null && mc.level.dimension().location().equals(part.level())) {
                if (LIGHTS.size() >= 64) LIGHTS.removeFirst();
                LIGHTS.addLast(new Light(part.level(), part.center().getCenter(), part.arrival(), mc.level.getGameTime()));
            }
            return;
        }
        if (part.kind() == Kind.END) {
            if (part.flight().equals(flight)) release();
            return;
        }
        if (!part.flight().equals(flight)) {
            release();
            flight = part.flight();
        }
        lastSeen = System.nanoTime();
        if (part.kind() == Kind.TRANSFER) {
            OrbitHandoff.begin(part);
            return;
        }
        StationView view = part.arrival() ? destination : departure;
        if (view == null || !part.level().equals(view.level) || !part.center().equals(view.center)) {
            if (view != null) view.close();
            view = new StationView(part);
            if (part.arrival()) destination = view;
            else departure = view;
        }
        view.accept(part);
    }

    @SubscribeEvent
    public static void disconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        release();
        LIGHTS.clear();
        OrbitHandoff.close();
    }

    private static void release() {
        if (departure != null) departure.close();
        if (destination != null) destination.close();
        departure = destination = null;
        flight = null;
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (!LIGHTS.isEmpty()) drawLights(event, mc.level.dimension().location(), mc.level.getGameTime(), partial);
        if (flight == null) return;
        if (mc.player == null || !(mc.player.getVehicle() instanceof RocketEntity rocket)
                || !flight.equals(rocket.flightId())) {
            if (System.nanoTime() - lastSeen > 30_000_000_000L) release();
            return;
        }
        lastSeen = System.nanoTime();
        double progress = rocket.spaceTravelProgress(partial);
        boolean transit = mc.level.dimension().equals(DynamicPlanetDimensionManager.spaceTravelDimensionKey());
        if (!transit && rocket.guidanceStage() == 7) {
            release();
            return;
        }
        if (transit && departure != null && (progress > 0.5 || progress * rocket.spaceTravelDurationTicks() >= 100)) {
            departure.close();
            departure = null;
        }
        if (departure != null) departure.prepare();
        if (destination != null) destination.prepare();
        if (!transit) return;
        boolean arrival = progress > 0.5;
        StationView view = arrival ? destination : departure;
        if (view == null || !(arrival ? rocket.arrivingInOrbit() : rocket.departingOrbit())) return;
        double span = SpaceTravelTrajectory.approachSpan(rocket.spaceTravelDurationTicks());
        double elapsed = (arrival ? 1 - progress : progress) / span;
        if (elapsed >= 1) return;
        // Preserve the world-space station position at the boundary, then accelerate it to a point.
        double quadratic = elapsed * elapsed;
        double extra = 180 * elapsed + 48000 * quadratic * quadratic;
        Vec3 approach = arrival ? rocket.stationApproachOffset(extra) : new Vec3(0, 128 + extra, 0);
        Vec3 dock = rocket.orbitDock(arrival);
        if (dock == null) return;
        Vec3 center = rocket.renderCenter();
        double feet = rocket.getBoundingBox().minY - rocket.getY();
        Vec3 offset = rocket.getPosition(partial).add(center.x, feet, center.z).subtract(approach)
                .subtract(event.getCamera().getPosition()).add(Vec3.atLowerCornerOf(view.center).subtract(dock));
        view.draw(event, offset, approach.length());
    }

    private static void drawLights(RenderLevelStageEvent event, ResourceLocation level, long tick, float partial) {
        LIGHTS.removeIf(light -> !level.equals(light.level) || tick - light.tick >= 40 || tick < light.tick);
        if (LIGHTS.isEmpty()) return;
        var shader = RenderSystem.getShader();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        try {
            var mesh = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            for (Light light : LIGHTS) {
                double t = (tick - light.tick + partial) / 40.0;
                double fade = light.arriving ? 1 - t : t;
                Vec3 glowPosition = light.arriving ? light.origin : light.origin.add(0, 128 + 560 * fade * fade, 0);
                Vec3 delta = glowPosition.subtract(event.getCamera().getPosition());
                Vec3 relative = delta.scale(Math.min(1, 40.0 / Math.max(1, delta.length())));
                var matrix = new Matrix4f(event.getModelViewMatrix()).translate((float)relative.x, (float)relative.y,
                        (float)relative.z).rotate(event.getCamera().rotation());
                float intensity = (float)(1 - fade);
                float radius = (float)relative.length() * (0.002f + 0.009f * intensity);
                glow(mesh, matrix, radius * 2.5f, 68, 164, 255, (int)(150 * intensity));
                glow(mesh, matrix, radius, 210, 244, 255, (int)(255 * intensity));
            }
            BufferUploader.drawWithShader(mesh.buildOrThrow());
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
            RenderSystem.setShader(() -> shader);
        }
    }

    private static void glow(BufferBuilder mesh, Matrix4f matrix, float radius, int red, int green, int blue, int alpha) {
        for (int i = 0; i < 16; ++i) {
            double a = i * Math.PI / 8;
            double b = (i + 1) * Math.PI / 8;
            mesh.addVertex(matrix, 0, 0, 0).setColor(red, green, blue, alpha);
            mesh.addVertex(matrix, radius * (float)Math.cos(a), radius * (float)Math.sin(a), 0).setColor(red, green, blue, 0);
            mesh.addVertex(matrix, radius * (float)Math.cos(b), radius * (float)Math.sin(b), 0).setColor(red, green, blue, 0);
        }
    }
}
