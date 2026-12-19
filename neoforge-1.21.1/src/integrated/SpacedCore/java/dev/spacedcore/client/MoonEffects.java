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

/** Dark, airless Moon sky driven by the shared lunar ephemeris. */
public final class MoonEffects extends DimensionSpecialEffects {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "moon");
    public static final MoonEffects INSTANCE = new MoonEffects();
    private static boolean warnedAboutFallback;

    private MoonEffects() {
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
        setupFog.run();
        MoonSkyRenderer.render(level, partialTick, modelViewMatrix, projectionMatrix);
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

    /**
     * Keep compatibility with older saves whose Moon level was sent with the
     * overworld visual type. Static Moon dimensions already use this effect
     * directly; the fallback only patches a mismatched client level.
     */
    public static void applyToDynamicMoon(ClientLevel level) {
        if (level == null || !level.dimension().location().equals(ID) || level.effects() instanceof MoonEffects) {
            return;
        }
        try {
            ObfuscationReflectionHelper.setPrivateValue(ClientLevel.class, level, INSTANCE, "effects");
        } catch (RuntimeException exception) {
            if (!warnedAboutFallback) {
                warnedAboutFallback = true;
                SpacedCore.LOGGER.warn("Could not install Moon client effects for the dynamic dimension", exception);
            }
        }
    }
}
