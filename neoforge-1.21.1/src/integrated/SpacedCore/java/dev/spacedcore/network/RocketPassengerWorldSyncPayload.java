package dev.spacedcore.network;

import dev.spacedcore.SpacedCore;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Requests a confirmation only after the passenger's destination world exists client-side. */
public record RocketPassengerWorldSyncPayload(
        int rocketEntityId,
        ResourceLocation rocketDimension,
        ResourceLocation destinationDimension
) implements CustomPacketPayload {
    public static final Type<RocketPassengerWorldSyncPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "rocket_passenger_world_sync")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, RocketPassengerWorldSyncPayload> STREAM_CODEC =
            StreamCodec.of(RocketPassengerWorldSyncPayload::write, RocketPassengerWorldSyncPayload::read);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(RegistryFriendlyByteBuf buffer, RocketPassengerWorldSyncPayload payload) {
        buffer.writeVarInt(payload.rocketEntityId);
        buffer.writeResourceLocation(payload.rocketDimension);
        buffer.writeResourceLocation(payload.destinationDimension);
    }

    private static RocketPassengerWorldSyncPayload read(RegistryFriendlyByteBuf buffer) {
        return new RocketPassengerWorldSyncPayload(
                buffer.readVarInt(), buffer.readResourceLocation(), buffer.readResourceLocation()
        );
    }
}
