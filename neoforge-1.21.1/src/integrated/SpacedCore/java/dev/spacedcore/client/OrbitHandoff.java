package dev.spacedcore.client;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.spacedcore.SpacedCore;
import dev.spacedcore.network.OrbitScenePayload;
import dev.spacedcore.rocket.RocketEntity;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Keep one GPU-only frame through the respawn handshake. Vanilla still ticks its load screen and acknowledges chunks. */
@EventBusSubscriber(modid = SpacedCore.MOD_ID, value = Dist.CLIENT)
public final class OrbitHandoff {
    private static TextureTarget frame;
    private static ResourceLocation from;
    private static UUID flight;
    private static long captured, started, ready;

    private OrbitHandoff() {}

    static void begin(OrbitScenePayload part) {
        if (frame == null || !part.flight().equals(flight)) return;
        long now = System.nanoTime();
        if (started == 0 && now - captured > 2_000_000_000L) return;
        from = part.level();
        started = now;
        ready = 0;
    }

    static void close() {
        if (frame != null) frame.destroyBuffers();
        frame = null;
        from = null;
        flight = null;
        started = captured = ready = 0;
    }

    @SubscribeEvent
    public static void renderScreen(ScreenEvent.Render.Pre event) {
        if (!(event.getScreen() instanceof ReceivingLevelScreen) || !pending(System.nanoTime())) return;
        draw(event.getGuiGraphics(), 1);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void renderHud(RenderGuiEvent.Pre event) {
        var mc = Minecraft.getInstance();
        long now = System.nanoTime();
        RocketEntity rocket = mc.player != null && mc.player.getVehicle() instanceof RocketEntity r ? r : null;
        if (pending(now)) {
            if (mc.screen instanceof ReceivingLevelScreen) return;
            if (ready == 0 && mc.level != null && !from.equals(mc.level.dimension().location())
                    && rocket != null && flight.equals(rocket.flightId())) ready = now;
            if (ready == 0 && now - started > 2_500_000_000L) ready = now;
            float blend = ready == 0 ? 0 : Math.min(1, (now - ready) / 350_000_000f);
            if (blend < 1) {
                draw(event.getGuiGraphics(), 1 - blend * blend * (3 - 2 * blend));
                return;
            }
            close();
        }
        if (frame != null && now - captured > 3_000_000_000L) close();
        if (rocket == null || !rocket.orbitalFlight() || rocket.flightId() == null || mc.screen instanceof ReceivingLevelScreen) return;
        if (rocket.guidanceStage() != 1 && (rocket.guidanceStage() != 6
                || (1 - rocket.spaceTravelProgress(0)) * rocket.spaceTravelDurationTicks() > 40)) return;
        long interval = rocket.guidanceStage() == 1 && rocket.getDeltaMovement().lengthSqr() < 0.25 ? 150_000_000L : 33_000_000L;
        if (now - captured < interval && rocket.flightId().equals(flight)) return;
        var main = mc.getMainRenderTarget();
        if (main.width <= 0 || main.height <= 0) return;
        // Limit transient GPU memory to one 1080p frame, even with a very large game window.
        double scale = Math.min(1, Math.min(1920.0 / main.width, 1080.0 / main.height));
        int w = Math.max(1, (int)(main.width * scale)), h = Math.max(1, (int)(main.height * scale));
        if (frame == null) frame = new TextureTarget(w, h, false, Minecraft.ON_OSX);
        else if (frame.width != w || frame.height != h) frame.resize(w, h, Minecraft.ON_OSX);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, frame.frameBufferId);
        GL30.glBlitFramebuffer(0, 0, main.width, main.height, 0, 0, w, h, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
        main.bindWrite(false);
        captured = now;
        flight = rocket.flightId();
    }

    private static boolean pending(long now) {
        if (started != 0 && now - started > 10_000_000_000L) close();
        return started != 0;
    }

    private static void draw(GuiGraphics graphics, float opacity) {
        graphics.flush();
        var shader = RenderSystem.getShader();
        int texture = RenderSystem.getShaderTexture(0);
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean write = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, frame.getColorTextureId());
        try {
            float width = graphics.guiWidth(), height = graphics.guiHeight();
            int alpha = Math.round(255 * opacity);
            var pose = graphics.pose().last().pose();
            var quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            quad.addVertex(pose, 0, 0, 0).setUv(0, 1).setColor(255, 255, 255, alpha);
            quad.addVertex(pose, 0, height, 0).setUv(0, 0).setColor(255, 255, 255, alpha);
            quad.addVertex(pose, width, height, 0).setUv(1, 0).setColor(255, 255, 255, alpha);
            quad.addVertex(pose, width, 0, 0).setUv(1, 1).setColor(255, 255, 255, alpha);
            BufferUploader.drawWithShader(quad.buildOrThrow());
        } finally {
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.setShader(() -> shader);
            if (!blend) RenderSystem.disableBlend();
            if (depth) RenderSystem.enableDepthTest();
            RenderSystem.depthMask(write);
        }
    }
}
