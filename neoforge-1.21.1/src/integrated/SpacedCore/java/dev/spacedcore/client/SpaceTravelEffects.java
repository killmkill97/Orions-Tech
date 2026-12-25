package dev.spacedcore.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.oriontech.neoforge.mixin.GameRendererAccess;
import dev.spacedcore.SpacedCore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Client effects for the short, scenery-driven interplanetary travel sequence. */
public final class SpaceTravelEffects extends DimensionSpecialEffects {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "space_travel");

    public SpaceTravelEffects() {
        super(Float.NaN, false, SkyType.NONE, true, true);
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 fogColor, float brightness) {
        return Vec3.ZERO;
    }

    @Override
    public boolean isFoggyAt(int x, int y) {
        return false;
    }

    @Override
    public boolean renderSky(
            ClientLevel level,
            int ticks,
            float partialTick,
            Matrix4f modelViewMatrix,
            Camera camera,
            Matrix4f projectionMatrix,
            boolean isFoggy,
            Runnable setupFog
    ) {
        // Keep the established travel presentation: it draws the full catalog
        // reliably regardless of entity synchronization distance.
        RenderSystem.clearColor(0.0F, 0.0F, 0.0F, 1.0F);
        RenderSystem.clear(16_384, false);
        setupFog.run();
        SpaceTravelHud.clearTarget();
        projectionMatrix = skyProjection(camera, projectionMatrix);
        if (!OrbitSkyRenderer.render(level, partialTick, modelViewMatrix, camera, projectionMatrix)) {
            SpaceTravelSkyRenderer.render(level, partialTick, modelViewMatrix, projectionMatrix);
        }
        return true;
    }

    static Matrix4f skyProjection(Camera camera, Matrix4f projection) {
        var mc = Minecraft.getInstance();
        if (!mc.options.bobView().get() || !(camera.getEntity() instanceof net.minecraft.world.entity.player.Player player)
                || (player.oBob == 0 && player.bob == 0)) return projection;

        // GameRenderer appends walking sway to the projection, not the view.
        // Undo exactly that transform on a copy so the station and hand still bob.
        PoseStack sway = new PoseStack();
        ((GameRendererAccess) mc.gameRenderer).orionstech$bobView(sway, camera.getPartialTickTime());
        return new Matrix4f(projection).mul(sway.last().pose().invert());
    }

    @Override
    public boolean renderClouds(
            ClientLevel level,
            int ticks,
            float partialTick,
            PoseStack poseStack,
            double camX,
            double camY,
            double camZ,
            Matrix4f modelViewMatrix,
            Matrix4f projectionMatrix
    ) {
        return true;
    }

    @Override
    public boolean renderSnowAndRain(
            ClientLevel level,
            int ticks,
            float partialTick,
            LightTexture lightTexture,
            double camX,
            double camY,
            double camZ
    ) {
        return true;
    }

    @Override
    public boolean tickRain(ClientLevel level, int ticks, Camera camera) {
        return true;
    }
}
