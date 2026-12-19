package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.machine.MachineGuiConfig;
import dev.oriontech.neoforge.machine.MachineKind;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import java.util.EnumMap;

/** Upper half of each 24x32 texture is idle, lower half is filled from the left. */
public final class MachineProgress {
    private static final EnumMap<MachineKind, ResourceLocation> SPRITES = new EnumMap<>(MachineKind.class);
    private static final ResourceLocation FURNACE = ResourceLocation.withDefaultNamespace("textures/gui/container/furnace.png");
    private static final ResourceLocation ARROW = ResourceLocation.withDefaultNamespace("container/furnace/burn_progress");

    static {
        for (var kind : MachineKind.values()) {
            SPRITES.put(kind, ResourceLocation.fromNamespaceAndPath("orionstech", "textures/gui/progress/" + kind.id() + ".png"));
        }
    }

    private MachineProgress() {}

    public static void draw(GuiGraphics g, MachineKind kind, int x, int y, long progress, long duration) {
        int width = duration <= 0 ? 0 : Math.clamp((int) Math.ceil(24.0 * progress / duration), 0, 24);
        if (!MachineGuiConfig.MACHINE_PROGRESS.get() || kind == MachineKind.ROCK_GENERATOR) {
            g.blit(FURNACE, x, y, 79, 34, 24, 16);
            if (width > 0) g.blitSprite(ARROW, 24, 16, 0, 0, x, y, width, 16);
            return;
        }
        var texture = SPRITES.get(kind);
        g.blit(texture, x, y, 0, 0, 24, 16, 24, 32);
        if (width > 0) g.blit(texture, x, y, 0, 16, width, 16, 24, 32);
    }
}
