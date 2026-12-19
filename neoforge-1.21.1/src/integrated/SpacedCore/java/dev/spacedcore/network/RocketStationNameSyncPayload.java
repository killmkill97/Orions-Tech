package dev.spacedcore.network;

import dev.spacedcore.SpacedCore;
import dev.spacedcore.rocket.RocketFacilityBlockEntity;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server-to-client synchronization of the name shown by an open facility GUI. */
public record RocketStationNameSyncPayload(int containerId, String name) implements CustomPacketPayload {
    public static final Type<RocketStationNameSyncPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "rocket_station_name_sync")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, RocketStationNameSyncPayload> STREAM_CODEC =
            StreamCodec.of(RocketStationNameSyncPayload::write, RocketStationNameSyncPayload::read);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(RegistryFriendlyByteBuf buffer, RocketStationNameSyncPayload payload) {
        buffer.writeVarInt(payload.containerId);
        buffer.writeUtf(payload.name, RocketFacilityBlockEntity.MAX_STATION_NAME_LENGTH);
    }

    private static RocketStationNameSyncPayload read(RegistryFriendlyByteBuf buffer) {
        return new RocketStationNameSyncPayload(
                buffer.readVarInt(),
                buffer.readUtf(RocketFacilityBlockEntity.MAX_STATION_NAME_LENGTH)
        );
    }
}
