package dev.spacedcore.network;

import dev.spacedcore.SpacedCore;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record RocketPassengerReadyPayload(int rocketEntityId, ResourceLocation dimension, boolean serverMounted) implements CustomPacketPayload {
    public static final Type<RocketPassengerReadyPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "rocket_passenger_ready")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, RocketPassengerReadyPayload> STREAM_CODEC =
            StreamCodec.of(RocketPassengerReadyPayload::write, RocketPassengerReadyPayload::read);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(RegistryFriendlyByteBuf buffer, RocketPassengerReadyPayload payload) {
        buffer.writeVarInt(payload.rocketEntityId);
        buffer.writeResourceLocation(payload.dimension);
        buffer.writeBoolean(payload.serverMounted);
    }

    private static RocketPassengerReadyPayload read(RegistryFriendlyByteBuf buffer) {
        return new RocketPassengerReadyPayload(buffer.readVarInt(), buffer.readResourceLocation(), buffer.readBoolean());
    }
}
