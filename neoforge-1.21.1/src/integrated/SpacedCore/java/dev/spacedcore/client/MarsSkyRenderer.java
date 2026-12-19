package dev.spacedcore.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import dev.spacedcore.SpacedCore;
import dev.spacedcore.space.FixedCelestialCatalog;
import dev.spacedcore.space.LunarAstronomy;
import dev.spacedcore.space.MarsAstronomy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Renders Mars' thin atmosphere and the catalog-based astronomical sky. */
public final class MarsSkyRenderer {
    private static final double TAU = Math.PI * 2.0D;
    private static final float SKY_DISTANCE = 120.0F;
    private static final float CELESTIAL_DISTANCE = 100.0F;
    private static final int SKY_SUBDIVISIONS = 20;
    private static final int DISC_SEGMENTS = 32;

    private MarsSkyRenderer() {
    }

    public static void render(ClientLevel level, float partialTick, Matrix4f modelViewMatrix) {
        double gameTick = level.getGameTime() + partialTick;
        MarsAstronomy.SkyState sky = MarsAstronomy.skyAt(gameTick);
        PoseStack poseStack = new PoseStack();
        poseStack.mulPose(modelViewMatrix);

        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        renderAtmosphere(poseStack, sky);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        float starVisibility = (float) (1.0D - smoothStep(-8.0D, 2.0D, sky.sunAltitudeDegrees()));
        FixedCelestialSkyRenderer.renderStars(
                poseStack,
                gameTick,
                MarsAstronomy::fixedSkyAt,
                starVisibility
        );

        List<RenderTarget> targets = new ArrayList<>(sky.bodies().size() + 1);
        targets.add(RenderTarget.sun(sky));
        for (MarsAstronomy.CelestialPosition body : sky.bodies()) {
            targets.add(RenderTarget.body(body));
        }
        targets.sort(Comparator.comparingDouble(RenderTarget::distanceKm).reversed());
        float daytimeVisibility = (float) (0.18D + 0.82D * starVisibility);
        for (RenderTarget target : targets) {
            if (target.sun()) {
                renderSun(poseStack, sky, target.angularRadiusDegrees());
            } else {
                renderBody(poseStack, target.body(), daytimeVisibility);
            }
        }

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
    }

    private static void renderAtmosphere(PoseStack poseStack, MarsAstronomy.SkyState sky) {
        Matrix4f matrix = poseStack.last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int face = 0; face < 6; face++) {
            for (int u = 0; u < SKY_SUBDIVISIONS; u++) {
                for (int v = 0; v < SKY_SUBDIVISIONS; v++) {
                    double u0 = -1.0D + 2.0D * u / SKY_SUBDIVISIONS;
                    double u1 = -1.0D + 2.0D * (u + 1) / SKY_SUBDIVISIONS;
                    double v0 = -1.0D + 2.0D * v / SKY_SUBDIVISIONS;
                    double v1 = -1.0D + 2.0D * (v + 1) / SKY_SUBDIVISIONS;
                    addSkyVertex(buffer, matrix, cubePoint(face, u0, v0), sky);
                    addSkyVertex(buffer, matrix, cubePoint(face, u1, v0), sky);
                    addSkyVertex(buffer, matrix, cubePoint(face, u1, v1), sky);
                    addSkyVertex(buffer, matrix, cubePoint(face, u0, v1), sky);
                }
            }
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static Vec3 cubePoint(int face, double u, double v) {
        return switch (face) {
            case 0 -> new Vec3(u, v, 1.0D).scale(SKY_DISTANCE);
            case 1 -> new Vec3(-u, v, -1.0D).scale(SKY_DISTANCE);
            case 2 -> new Vec3(1.0D, v, -u).scale(SKY_DISTANCE);
            case 3 -> new Vec3(-1.0D, v, u).scale(SKY_DISTANCE);
            case 4 -> new Vec3(u, 1.0D, -v).scale(SKY_DISTANCE);
            default -> new Vec3(u, -1.0D, v).scale(SKY_DISTANCE);
        };
    }

    private static void addSkyVertex(
            BufferBuilder buffer,
            Matrix4f matrix,
            Vec3 point,
            MarsAstronomy.SkyState sky
    ) {
        Vec3 direction = point.normalize();
        double sunAltitude = sky.sunAltitudeDegrees();
        double daylight = smoothStep(-10.0D, 4.0D, sunAltitude);
        double twilight = Math.exp(-Math.pow((sunAltitude - 0.5D) / 5.0D, 2.0D));
        double horizon = Math.pow(1.0D - Math.abs(direction.y), 0.72D);

        double red = lerp(31.0D, lerp(74.0D, 177.0D, horizon), daylight);
        double green = lerp(36.0D, lerp(58.0D, 119.0D, horizon), daylight);
        double blue = lerp(57.0D, lerp(72.0D, 83.0D, horizon), daylight);

        Vec3 sunDirection = direction(sky.sunAzimuthDegrees(), sky.sunAltitudeDegrees());
        double angularSeparation = Math.acos(clamp(direction.dot(sunDirection), -1.0D, 1.0D));
        double blueSunset = Math.exp(-Math.pow(angularSeparation / Math.toRadians(14.0D), 2.0D))
                * twilight
                * smoothStep(-0.16D, 0.08D, direction.y);
        red = lerp(red, 77.0D, blueSunset * 0.80D);
        green = lerp(green, 139.0D, blueSunset * 0.88D);
        blue = lerp(blue, 210.0D, blueSunset * 0.94D);

        buffer.addVertex(matrix, (float) point.x, (float) point.y, (float) point.z)
                .setColor(channel(red), channel(green), channel(blue), 255);
    }

    private static void renderSun(PoseStack poseStack, MarsAstronomy.SkyState sky, double angularRadiusDegrees) {
        if (sky.sunAltitudeDegrees() < -angularRadiusDegrees) {
            return;
        }
        double twilight = Math.exp(-Math.pow((sky.sunAltitudeDegrees() - 0.5D) / 5.0D, 2.0D));
        if (twilight > 0.015D) {
            renderSunGlow(poseStack, sky, (float) twilight);
        }

        poseStack.pushPose();
        orient(poseStack, sky.sunAzimuthDegrees(), sky.sunAltitudeDegrees());
        Matrix4f matrix = poseStack.last().pose();
        float radius = radiusFor(angularRadiusDegrees);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        buffer.addVertex(matrix, 0.0F, CELESTIAL_DISTANCE, 0.0F).setColor(255, 252, 235, 255);
        for (int index = 0; index <= DISC_SEGMENTS; index++) {
            double angle = TAU * index / DISC_SEGMENTS;
            buffer.addVertex(
                    matrix,
                    (float) Math.cos(angle) * radius,
                    CELESTIAL_DISTANCE,
                    (float) Math.sin(angle) * radius
            ).setColor(232, 241, 255, 255);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        poseStack.popPose();
    }

    private static void renderSunGlow(PoseStack poseStack, MarsAstronomy.SkyState sky, float twilight) {
        poseStack.pushPose();
        orient(poseStack, sky.sunAzimuthDegrees(), sky.sunAltitudeDegrees());
        Matrix4f matrix = poseStack.last().pose();
        drawGlow(matrix, 5.2F, Math.round(50.0F * twilight), 93, 165, 225);
        drawGlow(matrix, 2.3F, Math.round(75.0F * twilight), 134, 191, 237);
        poseStack.popPose();
    }

    private static void drawGlow(Matrix4f matrix, float radius, int alpha, int red, int green, int blue) {
        if (alpha <= 0) {
            return;
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        buffer.addVertex(matrix, 0.0F, CELESTIAL_DISTANCE, 0.0F).setColor(red, green, blue, alpha);
        for (int index = 0; index <= DISC_SEGMENTS; index++) {
            double angle = TAU * index / DISC_SEGMENTS;
            buffer.addVertex(
                    matrix,
                    (float) Math.cos(angle) * radius,
                    CELESTIAL_DISTANCE,
                    (float) Math.sin(angle) * radius
            ).setColor(red, green, blue, 0);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static void renderBody(PoseStack poseStack, MarsAstronomy.CelestialPosition body, float daytimeVisibility) {
        if (body.altitudeDegrees() < -body.angularRadiusDegrees()) {
            return;
        }
        poseStack.pushPose();
        orient(poseStack, body.azimuthDegrees(), body.altitudeDegrees());
        float radius = radiusFor(body.angularRadiusDegrees());
        ResourceLocation texture = textureFor(body.name());
        if (texture == null) {
            renderColoredDisc(poseStack, radius, body.color(), daytimeVisibility);
        } else {
            renderTexturedDisc(poseStack, radius, texture, daytimeVisibility);
        }
        if (body.illumination() < 0.9999D) {
            renderNightSide(
                    poseStack.last().pose(),
                    radius,
                    (float) body.illumination(),
                    (float) body.sunPositionAngleDegrees()
            );
        }
        poseStack.popPose();
    }

    private static void renderTexturedDisc(PoseStack poseStack, float radius, ResourceLocation texture, float alpha) {
        Matrix4f matrix = poseStack.last().pose();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.addVertex(matrix, -radius, CELESTIAL_DISTANCE, -radius).setUv(0.0F, 0.0F);
        buffer.addVertex(matrix, radius, CELESTIAL_DISTANCE, -radius).setUv(1.0F, 0.0F);
        buffer.addVertex(matrix, radius, CELESTIAL_DISTANCE, radius).setUv(1.0F, 1.0F);
        buffer.addVertex(matrix, -radius, CELESTIAL_DISTANCE, radius).setUv(0.0F, 1.0F);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void renderColoredDisc(PoseStack poseStack, float radius, int color, float alpha) {
        Matrix4f matrix = poseStack.last().pose();
        int red = color >> 16 & 0xFF;
        int green = color >> 8 & 0xFF;
        int blue = color & 0xFF;
        int a = Math.round(255.0F * alpha);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        buffer.addVertex(matrix, 0.0F, CELESTIAL_DISTANCE, 0.0F).setColor(red, green, blue, a);
        for (int index = 0; index <= DISC_SEGMENTS; index++) {
            double angle = TAU * index / DISC_SEGMENTS;
            buffer.addVertex(
                    matrix,
                    (float) Math.cos(angle) * radius,
                    CELESTIAL_DISTANCE,
                    (float) Math.sin(angle) * radius
            ).setColor(red, green, blue, a);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static void renderNightSide(Matrix4f matrix, float radius, float illumination, float sunPositionAngle) {
        float terminator = Math.clamp(illumination * 2.0F - 1.0F, -1.0F, 1.0F);
        double angle = Math.toRadians(sunPositionAngle);
        float lightX = (float) Math.cos(angle);
        float lightZ = (float) Math.sin(angle);
        float perpendicularX = -lightZ;
        float perpendicularZ = lightX;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int segment = 0; segment < DISC_SEGMENTS; segment++) {
            double firstAngle = -Math.PI * 0.5D + Math.PI * segment / DISC_SEGMENTS;
            double secondAngle = -Math.PI * 0.5D + Math.PI * (segment + 1) / DISC_SEGMENTS;
            addNightVertex(buffer, matrix, radius, -Math.cos(firstAngle), Math.sin(firstAngle), lightX, lightZ, perpendicularX, perpendicularZ);
            addNightVertex(buffer, matrix, radius, -terminator * Math.cos(firstAngle), Math.sin(firstAngle), lightX, lightZ, perpendicularX, perpendicularZ);
            addNightVertex(buffer, matrix, radius, -terminator * Math.cos(secondAngle), Math.sin(secondAngle), lightX, lightZ, perpendicularX, perpendicularZ);
            addNightVertex(buffer, matrix, radius, -Math.cos(secondAngle), Math.sin(secondAngle), lightX, lightZ, perpendicularX, perpendicularZ);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static void addNightVertex(
            BufferBuilder buffer,
            Matrix4f matrix,
            float radius,
            double alongLight,
            double perpendicular,
            float lightX,
            float lightZ,
            float perpendicularX,
            float perpendicularZ
    ) {
        float x = (float) ((alongLight * lightX + perpendicular * perpendicularX) * radius);
        float z = (float) ((alongLight * lightZ + perpendicular * perpendicularZ) * radius);
        buffer.addVertex(matrix, x, CELESTIAL_DISTANCE, z).setColor(0, 0, 0, 255);
    }

    private static ResourceLocation textureFor(String name) {
        String textureName = switch (name) {
            case "mercury", "venus", "earth", "moon", "jupiter", "saturn", "uranus", "neptune" -> name;
            default -> null;
        };
        return textureName == null
                ? null
                : ResourceLocation.fromNamespaceAndPath("spaced_core", "textures/environment/space_" + textureName + ".png");
    }

    private static void orient(PoseStack poseStack, double azimuthDegrees, double altitudeDegrees) {
        poseStack.mulPose(Axis.YP.rotationDegrees((float) azimuthDegrees));
        poseStack.mulPose(Axis.XP.rotationDegrees((float) (90.0D - altitudeDegrees)));
    }

    private static Vec3 direction(double azimuthDegrees, double altitudeDegrees) {
        double azimuth = Math.toRadians(azimuthDegrees);
        double altitude = Math.toRadians(altitudeDegrees);
        double horizontal = Math.cos(altitude);
        return new Vec3(Math.sin(azimuth) * horizontal, Math.sin(altitude), Math.cos(azimuth) * horizontal);
    }

    private static float radiusFor(double angularRadiusDegrees) {
        return (float) (CELESTIAL_DISTANCE * Math.tan(Math.toRadians(angularRadiusDegrees)));
    }

    private static double smoothStep(double edge0, double edge1, double value) {
        double factor = clamp((value - edge0) / (edge1 - edge0), 0.0D, 1.0D);
        return factor * factor * (3.0D - 2.0D * factor);
    }

    private static double lerp(double from, double to, double factor) {
        return from + (to - from) * factor;
    }

    private static int channel(double value) {
        return (int) Math.round(clamp(value, 0.0D, 255.0D));
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private record RenderTarget(
            MarsAstronomy.CelestialPosition body,
            boolean sun,
            double distanceKm,
            double angularRadiusDegrees
    ) {
        static RenderTarget sun(MarsAstronomy.SkyState sky) {
            return new RenderTarget(null, true, sky.sunDistanceKm(), sky.sunAngularRadiusDegrees());
        }

        static RenderTarget body(MarsAstronomy.CelestialPosition body) {
            return new RenderTarget(body, false, body.distanceKm(), body.angularRadiusDegrees());
        }
    }
}
