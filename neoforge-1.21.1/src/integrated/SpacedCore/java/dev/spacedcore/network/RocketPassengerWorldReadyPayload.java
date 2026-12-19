package dev.spacedcore.network;

import dev.spacedcore.SpacedCore;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client acknowledgement that its independent passenger transition has settled. */
public record RocketPassengerWorldReadyPayload(
        int rocketEntityId,
        ResourceLocation rocketDimension,
        ResourceLocation destinationDimension
) implements CustomPacketPayload {
    public static final Type<RocketPassengerWorldReadyPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "rocket_passenger_world_ready")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, RocketPassengerWorldReadyPayload> STREAM_CODEC =
            StreamCodec.of(RocketPassengerWorldReadyPayload::write, RocketPassengerWorldReadyPayload::read);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(RegistryFriendlyByteBuf buffer, RocketPassengerWorldReadyPayload payload) {
        buffer.writeVarInt(payload.rocketEntityId);
        buffer.writeResourceLocation(payload.rocketDimension);
        buffer.writeResourceLocation(payload.destinationDimension);
    }

    private static RocketPassengerWorldReadyPayload read(RegistryFriendlyByteBuf buffer) {
        return new RocketPassengerWorldReadyPayload(
                buffer.readVarInt(), buffer.readResourceLocation(), buffer.readResourceLocation()
        );
    }
}
