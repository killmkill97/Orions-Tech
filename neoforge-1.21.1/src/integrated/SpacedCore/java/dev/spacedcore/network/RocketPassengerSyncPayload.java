package dev.spacedcore.network;

import dev.spacedcore.SpacedCore;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record RocketPassengerSyncPayload(int rocketEntityId, ResourceLocation dimension, boolean serverMounted) implements CustomPacketPayload {
    public static final Type<RocketPassengerSyncPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "rocket_passenger_sync")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, RocketPassengerSyncPayload> STREAM_CODEC =
            StreamCodec.of(RocketPassengerSyncPayload::write, RocketPassengerSyncPayload::read);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(RegistryFriendlyByteBuf buffer, RocketPassengerSyncPayload payload) {
        buffer.writeVarInt(payload.rocketEntityId);
        buffer.writeResourceLocation(payload.dimension);
        buffer.writeBoolean(payload.serverMounted);
    }

    private static RocketPassengerSyncPayload read(RegistryFriendlyByteBuf buffer) {
        return new RocketPassengerSyncPayload(buffer.readVarInt(), buffer.readResourceLocation(), buffer.readBoolean());
    }
}
