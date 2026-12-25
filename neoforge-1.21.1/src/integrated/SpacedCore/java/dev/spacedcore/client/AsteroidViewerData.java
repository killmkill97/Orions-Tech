package dev.spacedcore.client;

import dev.spacedcore.space.AsteroidConfig;
import java.util.List;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** EMI reads the connected server's rules, never the client's config directory. */
@EventBusSubscriber(modid="orionstech",value=Dist.CLIENT)
public final class AsteroidViewerData {
    private static final List<AsteroidConfig.Type> DEFAULTS = AsteroidConfig.defaultTypes();
    private static volatile List<AsteroidConfig.Type> types = DEFAULTS;
    private static boolean received;
    private static java.util.UUID pending;
    private static int pages;
    private static final java.util.Map<Integer,List<AsteroidConfig.Type>> parts = new java.util.HashMap<>();
    public static void receive(dev.spacedcore.network.AsteroidTablePayload packet) {
        if (!packet.snapshot().equals(pending)) { pending = packet.snapshot();pages = packet.pages();parts.clear(); }
        if (pages != packet.pages()) return;
        parts.put(packet.page(),packet.types());
        if (parts.size() == pages) {
            var complete = new java.util.ArrayList<AsteroidConfig.Type>();
            for(int i=0;i<pages;i++) complete.addAll(parts.get(i));
            receive(complete);parts.clear();
        }
    }
    public static List<AsteroidConfig.Type> types() { return types; }
    public static void receive(List<AsteroidConfig.Type> value) {
        boolean changed = !received || !types.equals(value);
        types = List.copyOf(value); received = true;
        if (changed && net.neoforged.fml.ModList.get().isLoaded("emi")) dev.oriontech.neoforge.compat.emi.EbfEmiRefresh.refresh();
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { types = DEFAULTS; received = false; pending = null; parts.clear(); }
    private AsteroidViewerData() {}
}
