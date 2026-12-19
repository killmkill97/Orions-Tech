package dev.spacedcore.client;

import dev.spacedcore.SpacedCore;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Applies Moon visuals after vanilla creates a client level for the Moon dimension. */
@EventBusSubscriber(modid = SpacedCore.MOD_ID, value = Dist.CLIENT)
public final class MoonClientEvents {
    private MoonClientEvents() {
    }

    @SubscribeEvent
    public static void applyDynamicMoonEffects(ClientTickEvent.Post event) {
        MoonEffects.applyToDynamicMoon(Minecraft.getInstance().level);
    }
}
