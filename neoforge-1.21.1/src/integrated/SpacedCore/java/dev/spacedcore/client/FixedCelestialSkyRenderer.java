package dev.spacedcore.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import dev.spacedcore.space.FixedCelestialCatalog;
import dev.spacedcore.space.LunarAstronomy;
import dev.spacedcore.space.StarType;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiFunction;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

/** Renders the catalog's registered fixed stars without drawing constellation guide lines. */
public final class FixedCelestialSkyRenderer {
    private static final float SKY_DISTANCE = 99.0F;
    private static final int STAR_SEGMENTS = 16;

    private FixedCelestialSkyRenderer() {
    }

    public static void renderNightSky(PoseStack poseStack, double gameTick) {
        renderStars(poseStack, gameTick, LunarAstronomy::fixedSkyAt, 1.0F);
    }

    public static void renderStars(
            PoseStack poseStack,
            double gameTick,
            BiFunction<Double, FixedCelestialCatalog.Definition, LunarAstronomy.FixedSkyPosition> positionResolver,
            float visibility
    ) {
        float safeVisibility = Math.clamp(visibility, 0.0F, 1.0F);
        if (safeVisibility <= 0.0F || positionResolver == null) {
            return;
        }
        Map<String, PlacedStar> stars = new LinkedHashMap<>();
        for (FixedCelestialCatalog.Definition definition : FixedCelestialCatalog.definitions()) {
            LunarAstronomy.FixedSkyPosition position = positionResolver.apply(gameTick, definition);
            if (position.isVisible()) {
                stars.put(definition.id(), new PlacedStar(definition, position));
            }
        }
        for (PlacedStar star : stars.values()) {
            renderStar(poseStack, star.definition(), star.position(), safeVisibility);
        }
    }

    private static void renderStar(
            PoseStack poseStack,
            FixedCelestialCatalog.Definition definition,
            LunarAstronomy.FixedSkyPosition position,
            float visibility
    ) {
        int color = displayColor(definition);
        int[] rgb = rgb(color);
        float radius = radiusFor(definition);
        int alpha = Math.round(alphaFor(definition) * visibility);
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees((float) position.azimuthDegrees()));
        poseStack.mulPose(Axis.XP.rotationDegrees((float) (90.0D - position.altitudeDegrees())));
        Matrix4f matrix = poseStack.last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        buffer.addVertex(matrix, 0.0F, SKY_DISTANCE, 0.0F).setColor(rgb[0], rgb[1], rgb[2], alpha);
        for (int segment = 0; segment <= STAR_SEGMENTS; segment++) {
            double angle = Math.PI * 2.0D * segment / STAR_SEGMENTS;
            buffer.addVertex(
                    matrix,
                    (float) Math.cos(angle) * radius,
                    SKY_DISTANCE,
                    (float) Math.sin(angle) * radius
            ).setColor(rgb[0], rgb[1], rgb[2], 0);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        poseStack.popPose();
    }

    private static float radiusFor(FixedCelestialCatalog.Definition definition) {
        float base = switch (definition.type()) {
            case NEBULA -> 1.10F;
            case STAR_CLUSTER -> 0.70F;
            case RED_GIANT, BLUE_SUPERGIANT, SUPERNOVA -> 0.30F;
            case BLACK_HOLE -> 0.24F;
            case NEUTRON_STAR, MAGNETAR -> 0.18F;
            default -> 0.13F;
        };
        double distanceBoost = 1.0D + Math.max(0.0D, 4.0D - Math.log10(Math.max(1.0D, definition.distanceLightYears()))) * 0.08D;
        return Math.clamp((float) (base * distanceBoost), 0.08F, 1.30F);
    }

    private static int alphaFor(FixedCelestialCatalog.Definition definition) {
        return switch (definition.type()) {
            case NEBULA, STAR_CLUSTER -> 145;
            case BLACK_HOLE -> 180;
            default -> 230;
        };
    }

    private static int displayColor(FixedCelestialCatalog.Definition definition) {
        // A black-hole catalog color is intentionally dark, but a completely
        // black point would disappear against the Moon's black sky.
        return definition.type() == StarType.BLACK_HOLE && definition.color() < 0x202020
                ? 0x5C6A86
                : definition.color();
    }

    private static int[] rgb(int color) {
        return new int[]{color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF};
    }

    private record PlacedStar(
            FixedCelestialCatalog.Definition definition,
            LunarAstronomy.FixedSkyPosition position
    ) {
    }
}
