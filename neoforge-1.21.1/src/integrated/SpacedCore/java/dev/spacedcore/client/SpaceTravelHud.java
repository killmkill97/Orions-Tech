package dev.spacedcore.client;

import com.mojang.math.Axis;
import dev.spacedcore.rocket.RocketEntity;
import dev.spacedcore.space.DynamicPlanetDimensionManager;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Navigation overlay for the current passenger's transit, including surface transfers. */
public final class SpaceTravelHud {
    private static final int GREEN = 0xFF61FF92;
    private static final int SHADOW = 0xC0081D14;
    private static Target target;

    private SpaceTravelHud() {}

    static void clearTarget() {
        target = null;
    }

    // Capture the exact camera frame used by the planet shader, including orbital handoff.
    static void track(Matrix4f view, Matrix4f projection, Vec3 relative, double radius) {
        double distance = relative.length();
        if (!(distance > 0)) return;
        var eye = view.transformDirection(relative.scale(1 / distance).toVector3f());
        target = new Target(eye.x, eye.y, -eye.z, radius / distance,
                projection.m00(), projection.m11(), projection.m20(), projection.m21());
    }

    public static void render(GuiGraphics graphics, DeltaTracker delta) {
        var mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.level == null
                || !mc.level.dimension().equals(DynamicPlanetDimensionManager.spaceTravelDimensionKey())
                || !(mc.player.getVehicle() instanceof RocketEntity rocket) || !rocket.guidedFlight()) return;

        if (target != null && mc.gameRenderer.getMainCamera().getEntity() == mc.player) target.draw(graphics);
        long seconds = rocket.spaceTravelSecondsRemaining();
        Component text = seconds == 0 ? Component.translatable("hud.orionstech.travel.waiting")
                : Component.translatable("hud.orionstech.travel.eta", time(seconds));
        int width = mc.font.width(text);
        int x = (graphics.guiWidth() - width) / 2;
        graphics.fill(x - 6, 8, x + width + 6, 25, 0xCE06140E);
        graphics.fill(x - 6, 24, x + width + 6, 25, GREEN);
        graphics.drawString(mc.font, text, x, 12, GREEN, false);
    }

    static String time(long seconds) {
        return (seconds >= 3600 ? two(seconds / 3600) + ":" : "")
                + two(seconds / 60 % 60) + ":" + two(seconds % 60);
    }

    private static String two(long n) {
        return n < 10 ? "0" + n : Long.toString(n);
    }

    private record Target(double x, double y, double depth, double radius,
                          double scaleX, double scaleY, double offsetX, double offsetY) {
        void draw(GuiGraphics g) {
            int hw = g.guiWidth() / 2, hh = g.guiHeight() / 2;
            double dx = hw * (scaleX * x - offsetX * depth);
            double dy = hh * (offsetY * depth - scaleY * y);
            if (depth <= 0 || Math.abs(dx) >= (hw - 10) * depth || Math.abs(dy) >= (hh - 10) * depth) {
                arrow(g, hw, hh, dx, dy);
                return;
            }

            // Project the sphere's tangent lines. Close to arrival the planet can fill the view.
            double cx = hw, cy = hh;
            double rx = hw, ry = hh;
            if (depth > radius) {
                double d = depth * depth - radius * radius;
                cx = hw * (1 - offsetX + scaleX * x * depth / d);
                cy = hh * (1 + offsetY - scaleY * y * depth / d);
                rx = hw * scaleX * radius * Math.sqrt(d + x * x) / d;
                ry = hh * scaleY * radius * Math.sqrt(d + y * y) / d;
            }
            rx = Math.max(10, rx + 4);
            ry = Math.max(10, ry + 4);
            int left = (int)Math.round(Math.max(5, cx - rx));
            int right = (int)Math.round(Math.min(g.guiWidth() - 6, cx + rx));
            int top = (int)Math.round(Math.max(5, cy - ry));
            int bottom = (int)Math.round(Math.min(g.guiHeight() - 6, cy + ry));
            int arm = Math.clamp(Math.min(right - left, bottom - top) / 5, 5, 13);
            corner(g, left, top, arm, arm);
            corner(g, right, top, -arm, arm);
            corner(g, left, bottom, arm, -arm);
            corner(g, right, bottom, -arm, -arm);
        }
    }

    private static void corner(GuiGraphics g, int x, int y, int dx, int dy) {
        int x1 = Math.min(x, x + dx), x2 = Math.max(x, x + dx);
        int y1 = Math.min(y, y + dy), y2 = Math.max(y, y + dy);
        g.fill(x1 - 1, y - 1, x2 + 2, y + 2, SHADOW);
        g.fill(x - 1, y1 - 1, x + 2, y2 + 2, SHADOW);
        g.fill(x1, y, x2 + 1, y + 1, GREEN);
        g.fill(x, y1, x + 1, y2 + 1, GREEN);
    }

    private static void arrow(GuiGraphics g, int hw, int hh, double dx, double dy) {
        if (Math.abs(dx) + Math.abs(dy) < 0.0001) dy = 1;
        // Leave the timer and the vanilla hotbar, health and armor rows clear.
        int margin = dy < 0 ? 36 : 60;
        double scale = 1 / Math.max(Math.abs(dx) / Math.max(1, hw - 14), Math.abs(dy) / Math.max(1, hh - margin));
        var pose = g.pose();
        pose.pushPose();
        pose.translate(Math.round(hw + dx * scale), Math.round(hh + dy * scale), 0);
        pose.mulPose(Axis.ZP.rotation((float)Math.atan2(dy, dx)));
        for (int y = -5; y <= 5; y++) {
            int x = 3 - Math.abs(y);
            g.fill(x - 3, y, x + 2, y + 1, SHADOW);
            g.fill(x - 2, y, x + 1, y + 1, GREEN);
        }
        pose.popPose();
    }
}
