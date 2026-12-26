package dev.oriontech.neoforge.heat;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** One server snapshot and wire format for the heat monitor and EMI. */
public record CoolantCatalog(Map<String, Coolants.Properties> values) implements CustomPacketPayload {
    private static final Type<CoolantCatalog> TYPE = new Type<>(ResourceLocation.parse("orionstech:coolants"));
    static final StreamCodec<RegistryFriendlyByteBuf, CoolantCatalog> CODEC = StreamCodec.of((buf, catalog) -> {
        buf.writeVarInt(catalog.values.size());
        catalog.values.forEach((key, stats) -> {
            buf.writeUtf(key, 256);
            buf.writeDouble(stats.conductivity()).writeDouble(stats.specificHeat());
            buf.writeDouble(stats.minimum()).writeDouble(stats.maximum()).writeDouble(stats.failure());
        });
    }, buf -> {
        int count = buf.readVarInt();
        if (count < 0 || count > 1024) throw new IllegalArgumentException("Invalid coolant catalog");
        var entries = new TreeMap<String, Coolants.Properties>();
        for (int i = 0; i < count; i++) {
            entries.put(buf.readUtf(256), new Coolants.Properties(buf.readDouble(), buf.readDouble(),
                    buf.readDouble(), buf.readDouble(), buf.readDouble()));
        }
        return new CoolantCatalog(Collections.unmodifiableMap(entries));
    });

    static CoolantCatalog snapshot() {
        var entries = new TreeMap<String, Coolants.Properties>();
        Coolants.entries().forEach((fluid, stats) -> entries.put(BuiltInRegistries.FLUID.getKey(fluid).toString(), stats));
        if (entries.size() > 1024 || entries.keySet().stream().anyMatch(key -> key.length() > 256))
            return new CoolantCatalog(Map.of());
        return new CoolantCatalog(Collections.unmodifiableMap(entries));
    }

    @Override public Type<?> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, context) -> context.enqueueWork(() -> {
            if (ModList.get().isLoaded("emi")) dev.oriontech.neoforge.compat.emi.CoolantEmi.receive(packet.values);
        }));
    }

    public static void sync(OnDatapackSyncEvent event) {
        var snapshot = snapshot();
        if (event.getPlayer() != null) PacketDistributor.sendToPlayer(event.getPlayer(), snapshot);
        else PacketDistributor.sendToAllPlayers(snapshot);
    }
}
