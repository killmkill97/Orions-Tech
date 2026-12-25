package dev.spacedcore.network;

import dev.spacedcore.SpacedCore;
import dev.spacedcore.client.OrbitSkyRenderer;
import dev.spacedcore.space.OrbitDimensions;
import dev.spacedcore.space.SpaceCatalogSnapshot;
import dev.spacedcore.space.SpaceSavedData;
import dev.spacedcore.space.StarSystemSnapshot;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Send only the active remote system, once per arrival or login. Sol is built into both sides. */
@EventBusSubscriber(modid = SpacedCore.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public record OrbitSkyPayload(StarSystemSnapshot system) implements CustomPacketPayload {
    private static final Type<OrbitSkyPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "orbit_sky"));
    private static final StreamCodec<RegistryFriendlyByteBuf, OrbitSkyPayload> CODEC = SpaceCatalogPayload.STREAM_CODEC.map(
            payload -> new OrbitSkyPayload(payload.catalog().systems().getFirst()),
            payload -> new SpaceCatalogPayload(new SpaceCatalogSnapshot(List.of(payload.system()))));

    @Override public Type<OrbitSkyPayload> type() { return TYPE; }

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (payload, context) ->
                context.enqueueWork(() -> OrbitSkyRenderer.setRemoteSystem(payload.system())));
    }

    public static void sync(ServerPlayer player) {
        var level = player.serverLevel();
        if (!OrbitDimensions.isOrbit(level.dimension()) || OrbitDimensions.solar(level.dimension()) != null) return;
        var anchor = OrbitDimensions.find(level.getServer(), level.dimension());
        if (anchor == null) return;
        var systems = SpaceSavedData.get(level.getServer().overworld()).systems();
        for (int i = 0; i < systems.size(); i++) {
            var system = systems.get(i);
            if (system.name().equals(anchor.system())) {
                PacketDistributor.sendToPlayer(player, new OrbitSkyPayload(StarSystemSnapshot.from(i, system)));
                return;
            }
        }
    }
}
