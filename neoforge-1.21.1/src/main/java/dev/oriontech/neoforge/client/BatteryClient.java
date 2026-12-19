package dev.oriontech.neoforge.client;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oriontech.neoforge.battery.BatteryPayload;
import dev.oriontech.neoforge.battery.EnergyBatteryItem;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@EventBusSubscriber(modid = "orionstech", value = Dist.CLIENT)
public final class BatteryClient {
    private static final Map<Integer, UUID> KEYS = new HashMap<>();
    private static boolean loaded;

    private BatteryClient() {}

    public static void open(BatteryPayload packet) {
        if (Minecraft.getInstance().player != null) Minecraft.getInstance().setScreen(new BatteryScreen(packet));
    }

    private static Path path() { return FMLPaths.CONFIGDIR.get().resolve("orionstech-battery-keys.json"); }

    private static void load() {
        if (loaded) return;
        loaded = true;
        if (!Files.isRegularFile(path())) return;
        try {
            var data = JsonParser.parseString(Files.readString(path())).getAsJsonObject();
            for (var entry : data.entrySet()) {
                int key = entry.getValue().getAsInt();
                if (key == -1 || !DeviceKeyBindings.valid(key)) continue;
                UUID id = entry.getKey().equals("all") ? BatteryPayload.Toggle.ALL : UUID.fromString(entry.getKey());
                KEYS.put(key, id);
            }
        } catch (IOException | RuntimeException error) {
            LoggerFactory.getLogger(BatteryClient.class).warn("Cannot load battery keys", error);
        }
    }

    static int key(UUID id) {
        load();
        for (var entry : KEYS.entrySet()) if (id.equals(entry.getValue())) return entry.getKey();
        return -1;
    }

    static void save(BatteryPayload packet, String name, int individual, int all) {
        load();
        KEYS.values().removeIf(id -> id.equals(packet.id()) || id.equals(BatteryPayload.Toggle.ALL));
        if (individual != -1) KEYS.put(individual, packet.id());
        if (all != -1) KEYS.put(all, BatteryPayload.Toggle.ALL);
        var json = new JsonObject();
        KEYS.forEach((key, id) -> json.addProperty(id.equals(BatteryPayload.Toggle.ALL) ? "all" : id.toString(), key));
        try {
            Files.createDirectories(path().getParent());
            Files.writeString(path(), new GsonBuilder().setPrettyPrinting().create().toJson(json));
        } catch (IOException error) {
            LoggerFactory.getLogger(BatteryClient.class).warn("Cannot save battery keys", error);
        }
        if (!name.equals(packet.name())) PacketDistributor.sendToServer(new BatteryPayload(packet.hand(), packet.id(), name));
    }

    private static boolean trigger(int key) {
        var mc = Minecraft.getInstance();
        if (key == -1 || mc.screen != null || mc.player == null || !mc.player.isAlive() || mc.player.isSpectator()) return false;
        load();
        UUID id = KEYS.get(key);
        if (id == null) return false;
        var inventory = mc.player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i);
            if (stack.getItem() instanceof EnergyBatteryItem
                    && (id.equals(BatteryPayload.Toggle.ALL) || id.equals(EnergyBatteryItem.id(stack)))) {
                PacketDistributor.sendToServer(new BatteryPayload.Toggle(id));
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent public static void key(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_PRESS) trigger(event.getKey());
    }

    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Pre event) {
        if (event.getAction() == GLFW.GLFW_PRESS && trigger(-100 - event.getButton())) event.setCanceled(true);
    }
}
