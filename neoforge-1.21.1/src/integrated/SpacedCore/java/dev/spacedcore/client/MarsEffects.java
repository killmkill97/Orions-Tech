package dev.spacedcore.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.spacedcore.SpacedCore;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import org.joml.Matrix4f;

/** Dedicated Martian atmosphere and astronomical sky dimension effects. */
public final class MarsEffects extends DimensionSpecialEffects {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "mars");
    public static final MarsEffects INSTANCE = new MarsEffects();
    private static boolean warnedAboutFallback;

    private MarsEffects() {
        super(Float.NaN, false, SkyType.NONE, true, true);
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 fogColor, float brightness) {
        return fogColor.scale(brightness);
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
        setupFog.run();
        MarsSkyRenderer.render(level, partialTick, modelViewMatrix, projectionMatrix);
        return true;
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

    /** Installs the dedicated visuals if an older world's Mars level retained Overworld effects. */
    public static void applyToMars(ClientLevel level) {
        if (level == null || !level.dimension().location().equals(ID) || level.effects() instanceof MarsEffects) {
            return;
        }
        try {
            ObfuscationReflectionHelper.setPrivateValue(ClientLevel.class, level, INSTANCE, "effects");
        } catch (RuntimeException exception) {
            if (!warnedAboutFallback) {
                warnedAboutFallback = true;
                SpacedCore.LOGGER.warn("Could not install Mars client effects for the dimension", exception);
            }
        }
    }
}
