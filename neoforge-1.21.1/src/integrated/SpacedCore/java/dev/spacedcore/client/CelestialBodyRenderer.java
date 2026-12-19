package dev.spacedcore.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.spacedcore.SpacedCore;
import dev.spacedcore.space.CelestialBodyEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Renders physical catalog entities as spheres; no skybox billboard is used. */
public final class CelestialBodyRenderer extends EntityRenderer<CelestialBodyEntity> {
    private static final ResourceLocation EARTH_TEXTURE = id("space_earth");
    private static final ResourceLocation MOON_TEXTURE = id("space_moon");
    private static final ResourceLocation MERCURY_TEXTURE = id("space_mercury");
    private static final ResourceLocation VENUS_TEXTURE = id("space_venus");
    private static final ResourceLocation MARS_TEXTURE = id("space_mars");
    private static final ResourceLocation JUPITER_TEXTURE = id("space_jupiter");
    private static final ResourceLocation SATURN_TEXTURE = id("space_saturn");
    private static final ResourceLocation URANUS_TEXTURE = id("space_uranus");
    private static final ResourceLocation NEPTUNE_TEXTURE = id("space_neptune");
    private static final int LATITUDE_SEGMENTS = 12;
    private static final int LONGITUDE_SEGMENTS = 20;
    private static final float FLARE_DISTANCE = 64.0F;

    public CelestialBodyRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
        this.shadowStrength = 0.0F;
    }

    @Override
    public void render(CelestialBodyEntity body, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int packedLight) {
        float radius = body.radiusBlocks();
        int color = body.bodyColor();
        ResourceLocation texture = textureFor(body.bodyName());
        VertexConsumer consumer = texture == null
                ? buffers.getBuffer(RenderType.debugQuads())
                : buffers.getBuffer(RenderType.entityTranslucent(texture));
        poseStack.pushPose();
        renderSphere(poseStack, consumer, radius, color, texture != null, packedLight);
        poseStack.popPose();
        if (body.isStar()) {
            renderFlare(body, poseStack, buffers, radius, color);
        }
        super.render(body, entityYaw, partialTick, poseStack, buffers, packedLight);
    }

    private static void renderSphere(PoseStack poses, VertexConsumer consumer, float radius, int color,
                                     boolean textured, int packedLight) {
        if (!(radius > 0.0F) || !Float.isFinite(radius)) {
            return;
        }
        PoseStack.Pose pose = poses.last();
        int red = color >> 16 & 0xFF;
        int green = color >> 8 & 0xFF;
        int blue = color & 0xFF;
        for (int lat = 0; lat < LATITUDE_SEGMENTS; lat++) {
            double theta0 = Math.PI * lat / LATITUDE_SEGMENTS;
            double theta1 = Math.PI * (lat + 1) / LATITUDE_SEGMENTS;
            for (int lon = 0; lon < LONGITUDE_SEGMENTS; lon++) {
                double phi0 = Math.PI * 2.0D * lon / LONGITUDE_SEGMENTS;
                double phi1 = Math.PI * 2.0D * (lon + 1) / LONGITUDE_SEGMENTS;
                vertex(consumer, pose, radius, red, green, blue, packedLight, textured,
                        theta0, phi0, lat / (float) LATITUDE_SEGMENTS, lon / (float) LONGITUDE_SEGMENTS);
                vertex(consumer, pose, radius, red, green, blue, packedLight, textured,
                        theta0, phi1, lat / (float) LATITUDE_SEGMENTS, (lon + 1) / (float) LONGITUDE_SEGMENTS);
                vertex(consumer, pose, radius, red, green, blue, packedLight, textured,
                        theta1, phi1, (lat + 1) / (float) LATITUDE_SEGMENTS, (lon + 1) / (float) LONGITUDE_SEGMENTS);
                vertex(consumer, pose, radius, red, green, blue, packedLight, textured,
                        theta1, phi0, (lat + 1) / (float) LATITUDE_SEGMENTS, lon / (float) LONGITUDE_SEGMENTS);
            }
        }
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float radius,
                               int red, int green, int blue, int packedLight, boolean textured,
                               double theta, double phi, float v, float u) {
        float sinTheta = (float) Math.sin(theta);
        float x = (float) Math.cos(phi) * sinTheta * radius;
        float y = (float) Math.cos(theta) * radius;
        float z = (float) Math.sin(phi) * sinTheta * radius;
        float shade = 0.58F + 0.42F * Math.max(0.0F, y / Math.max(radius, 0.0001F));
        int r = Mth.clamp((int) (red * shade), 0, 255);
        int g = Mth.clamp((int) (green * shade), 0, 255);
        int b = Mth.clamp((int) (blue * shade), 0, 255);
        consumer.addVertex(pose, x, y, z).setColor(r, g, b, 255);
        if (textured) {
            consumer.setUv(u, v).setOverlay(0).setLight(0xF000F0).setNormal(pose, x, y, z);
        }
    }

    private void renderFlare(CelestialBodyEntity body, PoseStack poses, MultiBufferSource buffers,
                             float radius, int color) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.cameraEntity == null) {
            return;
        }
        float distance = (float) Math.sqrt(body.distanceToSqr(minecraft.cameraEntity));
        if (distance < FLARE_DISTANCE) {
            return;
        }
        float size = Math.max(radius * 1.4F, Math.min(16.0F, distance * 0.015F));
        float thickness = Math.max(size * 0.16F, 0.025F);
        int red = color >> 16 & 0xFF;
        int green = color >> 8 & 0xFF;
        int blue = color & 0xFF;
        VertexConsumer consumer = buffers.getBuffer(RenderType.debugQuads());
        poses.pushPose();
        poses.mulPose(this.entityRenderDispatcher.cameraOrientation());
        PoseStack.Pose pose = poses.last();
        quad(consumer, pose, -thickness, -size, thickness, size, red, green, blue, 155);
        quad(consumer, pose, -size, -thickness, size, thickness, red, green, blue, 155);
        poses.popPose();
    }

    private static void quad(VertexConsumer consumer, PoseStack.Pose pose, float x0, float y0,
                             float x1, float y1, int red, int green, int blue, int alpha) {
        consumer.addVertex(pose, x0, y0, 0.0F).setColor(red, green, blue, alpha);
        consumer.addVertex(pose, x1, y0, 0.0F).setColor(red, green, blue, alpha);
        consumer.addVertex(pose, x1, y1, 0.0F).setColor(red, green, blue, alpha);
        consumer.addVertex(pose, x0, y1, 0.0F).setColor(red, green, blue, alpha);
    }

    private static ResourceLocation textureFor(String name) {
        if (name == null) return null;
        return switch (name.toLowerCase(java.util.Locale.ROOT)) {
            case "mercury" -> MERCURY_TEXTURE;
            case "venus" -> VENUS_TEXTURE;
            case "earth" -> EARTH_TEXTURE;
            case "moon" -> MOON_TEXTURE;
            case "mars" -> MARS_TEXTURE;
            case "jupiter" -> JUPITER_TEXTURE;
            case "saturn" -> SATURN_TEXTURE;
            case "uranus" -> URANUS_TEXTURE;
            case "neptune" -> NEPTUNE_TEXTURE;
            default -> null;
        };
    }

    private static ResourceLocation id(String textureName) {
        return ResourceLocation.fromNamespaceAndPath("spaced_core", "textures/environment/" + textureName + ".png");
    }

    @Override
    public ResourceLocation getTextureLocation(CelestialBodyEntity entity) {
        return textureFor(entity.bodyName()) == null ? TextureAtlas.LOCATION_BLOCKS : textureFor(entity.bodyName());
    }
}
