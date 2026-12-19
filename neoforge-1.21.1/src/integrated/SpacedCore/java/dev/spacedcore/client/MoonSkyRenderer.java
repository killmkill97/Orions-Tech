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
import dev.spacedcore.space.LunarAstronomy;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/** Renders the Moon's black sky from the shared lunar ephemeris. */
public final class MoonSkyRenderer {
    private static final ResourceLocation EARTH_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "spaced_core", "textures/environment/space_earth.png"
    );
    private static final float CELESTIAL_DISTANCE = 100.0F;
    private static final float SKYBOX_DISTANCE = 120.0F;

    private MoonSkyRenderer() {
    }

    public static void render(ClientLevel level, float partialTick, Matrix4f modelViewMatrix, Matrix4f projectionMatrix) {
        PoseStack poseStack = new PoseStack();
        poseStack.mulPose(modelViewMatrix);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        // A custom sky renderer must paint its own background.  Without this
        // cube the clear/fog colour from the biome is visible at some angles.
        RenderSystem.disableBlend();
        renderBlackSky(poseStack);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        LunarAstronomy.SkyState sky = LunarAstronomy.skyAt(level.getGameTime() + partialTick);
        // Fixed catalog bodies are only drawn on the lunar night side. Their
        // positions come from catalog coordinates and the shared lunar clock,
        // not from camera- or X/Z-dependent hard-coded points.
        if (!sky.isSunVisible()) {
            FixedCelestialSkyRenderer.renderNightSky(poseStack, level.getGameTime() + partialTick);
        }
        if (sky.isSunVisible()) {
            renderSun(
                    poseStack,
                    (float) sky.sunAzimuthDegrees(),
                    polarAngle(sky.sunAltitudeDegrees()),
                    radiusForAngularRadius(sky.sunAngularRadiusDegrees())
            );
        }
        if (sky.isEarthVisible()) {
            renderBody(
                    poseStack,
                    projectionMatrix,
                    EARTH_TEXTURE,
                    (float) sky.earthAzimuthDegrees(),
                    polarAngle(sky.earthAltitudeDegrees()),
                    radiusForAngularRadius(sky.earthAngularRadiusDegrees()),
                    (float) sky.earthRotationDegrees(),
                    (float) sky.earthIllumination(),
                    (float) sky.earthSunPositionAngleDegrees()
            );
        }

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
    }

    private static void renderBlackSky(PoseStack poseStack) {
        Matrix4f matrix = poseStack.last().pose();
        float distance = SKYBOX_DISTANCE;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        addBlackFace(buffer, matrix, -distance, distance, -distance, -distance, distance, distance,
                distance, distance, distance, distance, distance, -distance);
        addBlackFace(buffer, matrix, -distance, -distance, distance, -distance, -distance, -distance,
                distance, -distance, -distance, distance, -distance, distance);
        addBlackFace(buffer, matrix, -distance, -distance, distance, distance, -distance, distance,
                distance, distance, distance, -distance, distance, distance);
        addBlackFace(buffer, matrix, distance, -distance, -distance, -distance, -distance, -distance,
                -distance, distance, -distance, distance, distance, -distance);
        addBlackFace(buffer, matrix, distance, -distance, distance, distance, -distance, -distance,
                distance, distance, -distance, distance, distance, distance);
        addBlackFace(buffer, matrix, -distance, -distance, -distance, -distance, -distance, distance,
                -distance, distance, distance, -distance, distance, -distance);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static void addBlackFace(
            BufferBuilder buffer,
            Matrix4f matrix,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float x4, float y4, float z4
    ) {
        buffer.addVertex(matrix, x1, y1, z1).setColor(0, 0, 0, 255);
        buffer.addVertex(matrix, x2, y2, z2).setColor(0, 0, 0, 255);
        buffer.addVertex(matrix, x3, y3, z3).setColor(0, 0, 0, 255);
        buffer.addVertex(matrix, x4, y4, z4).setColor(0, 0, 0, 255);
    }

    private static float polarAngle(double altitudeDegrees) {
        return (float) (90.0D - altitudeDegrees);
    }

    private static float radiusForAngularRadius(double angularRadiusDegrees) {
        return (float) (CELESTIAL_DISTANCE * Math.tan(Math.toRadians(angularRadiusDegrees)));
    }

    private static void renderBody(
            PoseStack poseStack,
            Matrix4f projectionMatrix,
            ResourceLocation texture,
            float yaw,
            float pitch,
            float radius,
            float rotation,
            float illumination,
            float sunPositionAngle
    ) {
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        Matrix4f celestialMatrix = new Matrix4f(poseStack.last().pose());
        poseStack.mulPose(Axis.YP.rotationDegrees(rotation));
        Matrix4f matrix = poseStack.last().pose();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.addVertex(matrix, -radius, CELESTIAL_DISTANCE, -radius).setUv(0.0F, 0.0F);
        buffer.addVertex(matrix, radius, CELESTIAL_DISTANCE, -radius).setUv(1.0F, 0.0F);
        buffer.addVertex(matrix, radius, CELESTIAL_DISTANCE, radius).setUv(1.0F, 1.0F);
        buffer.addVertex(matrix, -radius, CELESTIAL_DISTANCE, radius).setUv(0.0F, 1.0F);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        renderEarthNightSide(celestialMatrix, radius, illumination, sunPositionAngle);
        poseStack.popPose();
    }

    /** Draws the dark half of the Earth as the ellipse required by a lit sphere, not a brightness fade. */
    private static void renderEarthNightSide(Matrix4f matrix, float radius, float illumination, float sunPositionAngle) {
        if (illumination >= 0.9999F) {
            return;
        }
        float terminator = Math.clamp(illumination * 2.0F - 1.0F, -1.0F, 1.0F);
        double angle = Math.toRadians(sunPositionAngle);
        float lightX = (float) Math.cos(angle);
        float lightZ = (float) Math.sin(angle);
        float perpendicularX = -lightZ;
        float perpendicularZ = lightX;
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int segment = 0; segment < 48; segment++) {
            double firstAngle = -Math.PI * 0.5D + Math.PI * segment / 48.0D;
            double secondAngle = -Math.PI * 0.5D + Math.PI * (segment + 1) / 48.0D;
            addNightSideVertex(buffer, matrix, radius, -Math.cos(firstAngle), Math.sin(firstAngle),
                    lightX, lightZ, perpendicularX, perpendicularZ);
            addNightSideVertex(buffer, matrix, radius, -terminator * Math.cos(firstAngle), Math.sin(firstAngle),
                    lightX, lightZ, perpendicularX, perpendicularZ);
            addNightSideVertex(buffer, matrix, radius, -terminator * Math.cos(secondAngle), Math.sin(secondAngle),
                    lightX, lightZ, perpendicularX, perpendicularZ);
            addNightSideVertex(buffer, matrix, radius, -Math.cos(secondAngle), Math.sin(secondAngle),
                    lightX, lightZ, perpendicularX, perpendicularZ);
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static void addNightSideVertex(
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

    /** Vanilla's sun texture has an opaque black background, so draw a clean disc directly. */
    private static void renderSun(PoseStack poseStack, float yaw, float pitch, float radius) {
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        Matrix4f matrix = poseStack.last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        buffer.addVertex(matrix, 0.0F, CELESTIAL_DISTANCE, 0.0F).setColor(255, 250, 210, 255);
        for (int index = 0; index <= 24; index++) {
            double angle = Math.PI * 2.0D * index / 24.0D;
            buffer.addVertex(
                    matrix,
                    (float) Math.cos(angle) * radius,
                    CELESTIAL_DISTANCE,
                    (float) Math.sin(angle) * radius
            ).setColor(255, 202, 68, 255);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        poseStack.popPose();
    }
}
