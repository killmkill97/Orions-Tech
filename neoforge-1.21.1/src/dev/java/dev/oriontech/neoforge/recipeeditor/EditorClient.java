package dev.oriontech.neoforge.recipeeditor;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleMenuProvider;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.*;
import org.lwjgl.glfw.GLFW;

/** The local development client owns both the checkout and the integrated server. */
@EventBusSubscriber(modid="orionstech", value=Dist.CLIENT)
public final class EditorClient {
    static final KeyMapping KEY = new KeyMapping("OT 레시피 편집기", GLFW.GLFW_KEY_K, "Orion's Tech");

    @EventBusSubscriber(modid="orionstech", bus=EventBusSubscriber.Bus.MOD, value=Dist.CLIENT)
    public static final class Registration {
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event) {
            if (enabled()) event.register(KEY);
        }
        @SubscribeEvent public static void screens(RegisterMenuScreensEvent event) {
            if (enabled()) event.register(EditorMenu.TYPE, EditorScreen::new);
        }
    }

    static boolean enabled() { return !FMLEnvironment.production && EditorMenu.PROJECT != null; }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!enabled() || !KEY.consumeClick()) return;
        var mc=Minecraft.getInstance();
        var server=mc.getSingleplayerServer();
        if (server==null || mc.player==null || mc.screen!=null) return;
        var uuid=mc.player.getUUID();
        server.execute(() -> {
            var player=server.getPlayerList().getPlayer(uuid);
            if (player!=null && server.isSingleplayerOwner(player.getGameProfile()) && player.containerMenu==player.inventoryMenu)
                player.openMenu(new SimpleMenuProvider((id,inv,p)->new EditorMenu(id,inv),Component.literal("OT 레시피 편집기")));
        });
    }
}

