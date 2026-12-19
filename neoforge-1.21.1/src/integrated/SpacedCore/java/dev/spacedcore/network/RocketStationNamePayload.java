package dev.spacedcore.network;

import dev.spacedcore.SpacedCore;
import dev.spacedcore.rocket.RocketFacilityBlockEntity;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Carries a rocket-station name from the facility screen to the server. */
public record RocketStationNamePayload(int containerId, String name) implements CustomPacketPayload {
    public static final Type<RocketStationNamePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "rocket_station_name_set")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, RocketStationNamePayload> STREAM_CODEC =
            StreamCodec.of(RocketStationNamePayload::write, RocketStationNamePayload::read);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(RegistryFriendlyByteBuf buffer, RocketStationNamePayload payload) {
        buffer.writeVarInt(payload.containerId);
        buffer.writeUtf(payload.name, RocketFacilityBlockEntity.MAX_STATION_NAME_LENGTH);
    }

    private static RocketStationNamePayload read(RegistryFriendlyByteBuf buffer) {
        return new RocketStationNamePayload(
                buffer.readVarInt(),
                buffer.readUtf(RocketFacilityBlockEntity.MAX_STATION_NAME_LENGTH)
        );
    }
}
