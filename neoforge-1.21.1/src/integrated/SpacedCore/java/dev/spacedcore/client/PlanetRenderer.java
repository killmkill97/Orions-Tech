package dev.spacedcore.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.spacedcore.space.PlanetModel;
import java.io.IOException;
import java.util.EnumMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Bounded ray/ellipsoid intersections in camera-relative coordinates. */
final class PlanetRenderer implements AutoCloseable {
    private static ShaderInstance shader;
    private static final EnumMap<PlanetModel, ResourceLocation> MAPS = new EnumMap<>(PlanetModel.class);
    private static final ResourceLocation CLOUDS = map("earth_clouds");
    private static final ResourceLocation NIGHT = map("earth_nightmap");
    private static final ResourceLocation RINGS = map("saturn_ring_alpha");
    private static final ResourceLocation STARS = map("stars_milky_way");
    static {
        for (PlanetModel model : PlanetModel.values()) {
            MAPS.put(model, map(switch (model) {
                case EARTH -> "earth_daymap";
                case VENUS -> "venus_atmosphere";
                case OTHER, SUN -> "moon";
                default -> model.id;
            }));
        }
    }

    private static ResourceLocation map(String name) {
        return ResourceLocation.parse("orionstech:textures/planet/" + name + ".png");
    }

    static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                ResourceLocation.parse("orionstech:planet"), DefaultVertexFormat.POSITION), s -> shader = s);
    }

    private final Matrix4f view, projection, inverse;
    private final double seconds;
    private final float pixel;
    private final int tex0 = RenderSystem.getShaderTexture(0);
    private final int tex1 = RenderSystem.getShaderTexture(1);
    private final int tex2 = RenderSystem.getShaderTexture(2);
    private final ShaderInstance previous = RenderSystem.getShader();

    PlanetRenderer(Matrix4f view, Matrix4f projection, double seconds) {
        this.view = new Matrix4f(view).setTranslation(0, 0, 0);
        this.projection = projection;
        // Unproject directions from the eye. Translation would displace the
        // shader's near-plane sample even though the sky is effectively at infinity.
        this.inverse = new Matrix4f(projection).m30(0).m31(0).m32(-1).m33(0).mul(this.view).invert();
        this.seconds = seconds;
        this.pixel = 2f / (Math.max(1, Minecraft.getInstance().getWindow().getHeight()) * Math.abs(projection.m11()));
    }

    void draw(PlanetModel model, Vec3 relative, double radius, Vec3 sunlight, int color, float opacity, boolean marker) {
        double distance = relative.length();
        if (shader == null || distance <= 0 || radius <= 0 || opacity <= 0) return;
        float angular = (float)Math.min(0.999999, radius / distance);
        if (!marker && angular < pixel * 0.05f) return;
        Vec3 unit = relative.scale(1.0 / distance);
        Vector3f eye = view.transformDirection(unit.toVector3f());
        // Project a conservative bounding box. A nearby horizon can cross the camera plane.
        float extent = angular * (model == PlanetModel.SATURN ? 2.35f : model == PlanetModel.SUN ? 7f : 1.04f)
                + pixel * (model == PlanetModel.SUN ? 10 : 3);
        float depth = -eye.z;
        if (depth + extent <= 0) return;
        float left = -1, right = 1, bottom = -1, top = 1;
        if (depth > extent) {
            float a = depth - extent, b = depth + extent;
            float x = eye.x - extent, y = eye.y - extent;
            left = Math.max(left, projection.m00() * x / (x < 0 ? a : b) - projection.m20());
            bottom = Math.max(bottom, projection.m11() * y / (y < 0 ? a : b) - projection.m21());
            x += 2 * extent;
            y += 2 * extent;
            right = Math.min(right, projection.m00() * x / (x > 0 ? a : b) - projection.m20());
            top = Math.min(top, projection.m11() * y / (y > 0 ? a : b) - projection.m21());
            if (left >= right || bottom >= top) return;
        }
        RenderSystem.setShader(() -> shader);
        if (model != PlanetModel.SUN && angular > pixel * 0.6f) {
            RenderSystem.setShaderTexture(0, MAPS.get(model));
            RenderSystem.setShaderTexture(1, model == PlanetModel.EARTH ? CLOUDS
                    : model == PlanetModel.SATURN ? RINGS : MAPS.get(model));
            RenderSystem.setShaderTexture(2, model == PlanetModel.EARTH ? NIGHT : MAPS.get(model));
        } else {
            // Avoid loading detailed maps for subpixel objects.
            for (int i = 0; i < 3; i++) RenderSystem.setShaderTexture(i, STARS);
        }
        shader.safeGetUniform("InvViewProjection").set(inverse);
        shader.safeGetUniform("CloudDrift").set((float)((seconds / PlanetModel.EARTH.periodSeconds * 0.12) % 1));
        shader.safeGetUniform("Centre").set((float)unit.x, (float)unit.y, (float)unit.z, angular);
        shader.safeGetUniform("LightDir").set((float)sunlight.x, (float)sunlight.y, (float)sunlight.z);
        shader.safeGetUniform("Geometry").set(model.polarRatio, model.tilt,
                (float)(seconds % model.periodSeconds / model.periodSeconds), pixel);
        shader.safeGetUniform("Haze").set(red(model.haze), green(model.haze), blue(model.haze), model.atmosphere);
        shader.safeGetUniform("Tint").set(red(color), green(color), blue(color), opacity);
        shader.safeGetUniform("Planet").set(switch (model) {
            case SUN -> 0;
            case EARTH -> 1;
            case SATURN -> 2;
            case VENUS -> 3;
            case OTHER -> 4;
            default -> 5;
        });
        quad(left, bottom, right, top);
    }

    void background() {
        if (shader == null) return;
        RenderSystem.setShader(() -> shader);
        for (int i = 0; i < 3; i++) RenderSystem.setShaderTexture(i, STARS);
        shader.safeGetUniform("InvViewProjection").set(inverse);
        shader.safeGetUniform("Planet").set(-1);
        quad(-1, -1, 1, 1);
    }

    private static void quad(float left, float bottom, float right, float top) {
        var quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        quad.addVertex(left, bottom, 0);
        quad.addVertex(right, bottom, 0);
        quad.addVertex(right, top, 0);
        quad.addVertex(left, top, 0);
        BufferUploader.drawWithShader(quad.buildOrThrow());
    }

    /** The surface ephemerides supply direction, phase and the sun's angle in the tangent plane. */
    void fromSurface(PlanetModel model, double azimuth, double altitude, double angularRadius,
                     double illumination, double positionAngle, int color, float opacity) {
        double a = Math.toRadians(azimuth), h = Math.toRadians(altitude), p = Math.toRadians(positionAngle);
        Vec3 dir = new Vec3(Math.sin(a)*Math.cos(h), Math.sin(h), Math.cos(a)*Math.cos(h));
        Vec3 right = new Vec3(Math.cos(a), 0, -Math.sin(a));
        double phase = Math.clamp(illumination*2 - 1, -1.0, 1.0);
        Vec3 light = right.scale(Math.cos(p)).add(right.cross(dir).scale(Math.sin(p)))
                .scale(Math.sqrt(1 - phase*phase)).subtract(dir.scale(phase));
        draw(model, dir, Math.tan(Math.toRadians(angularRadius)), light, color, opacity, true);
    }

    private static float red(int c) { return ((c >>> 16) & 255) / 255f; }
    private static float green(int c) { return ((c >>> 8) & 255) / 255f; }
    private static float blue(int c) { return (c & 255) / 255f; }

    @Override public void close() {
        RenderSystem.setShaderTexture(0, tex0);
        RenderSystem.setShaderTexture(1, tex1);
        RenderSystem.setShaderTexture(2, tex2);
        RenderSystem.setShader(() -> previous);
    }
}
