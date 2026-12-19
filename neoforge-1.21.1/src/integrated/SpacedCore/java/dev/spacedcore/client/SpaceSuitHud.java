package dev.spacedcore.client;

import dev.spacedcore.network.SpaceSuitStatusPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Small top-left readout for the server-authoritative suit saturation. */
public final class SpaceSuitHud {
    private static int saturation;
    private static int maximum;
    private static int oxygenMb;
    private static boolean hasSuit;

    private SpaceSuitHud() {
    }

    public static void setStatus(SpaceSuitStatusPayload payload) {
        saturation = Math.max(0, payload.saturation());
        maximum = Math.max(1, payload.maximum());
        oxygenMb = Math.max(0, payload.oxygenMb());
        hasSuit = payload.hasSuit();
    }

    public static void render(GuiGraphics graphics, net.minecraft.client.DeltaTracker deltaTracker) {
        if (!hasSuit || Minecraft.getInstance().player == null) {
            return;
        }
        int color = saturation <= maximum / 4
                ? 0xFFFF5555
                : saturation <= maximum / 2 ? 0xFFFFAA00 : 0xFF55FFFF;
        graphics.drawString(
                Minecraft.getInstance().font,
                Component.translatable("hud.spaced_core.space_suit.oxygen", saturation, maximum),
                8,
                8,
                color,
                true
        );
        graphics.drawString(
                Minecraft.getInstance().font,
                Component.translatable("hud.spaced_core.space_suit.oxygen_amount", oxygenMb),
                8,
                20,
                0xFFFFFFFF,
                true
        );
    }
}
