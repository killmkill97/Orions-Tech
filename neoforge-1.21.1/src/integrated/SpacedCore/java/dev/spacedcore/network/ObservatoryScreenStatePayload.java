package dev.spacedcore.network;

import dev.spacedcore.SpacedCore;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Synchronizes the client-side orbital map view with the observatory block entity. */
public record ObservatoryScreenStatePayload(
        int containerId,
        boolean initialized,
        int focusSystemIndex,
        int selectedSolarPlanet,
        double localZoom,
        double overviewZoom,
        double overviewCenterX,
        double overviewCenterY,
        double localCenterXAu,
        double localCenterYAu,
        int lockedPlanetSystem,
        int lockedPlanetIndex,
        int locallySelectedSystem,
        int locallySelectedPlanet,
        int selectedBody,
        int selectedMoonIndex,
        String selectedSatelliteUuid,
        int overviewReturnSystem,
        int catalogScroll,
        boolean catalogCollapsed
) implements CustomPacketPayload {
    public static final Type<ObservatoryScreenStatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "observatory_screen_state")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, ObservatoryScreenStatePayload> STREAM_CODEC =
            StreamCodec.of(ObservatoryScreenStatePayload::write, ObservatoryScreenStatePayload::read);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(RegistryFriendlyByteBuf buffer, ObservatoryScreenStatePayload payload) {
        buffer.writeVarInt(payload.containerId);
        buffer.writeBoolean(payload.initialized);
        buffer.writeVarInt(payload.focusSystemIndex);
        buffer.writeVarInt(payload.selectedSolarPlanet);
        buffer.writeDouble(payload.localZoom);
        buffer.writeDouble(payload.overviewZoom);
        buffer.writeDouble(payload.overviewCenterX);
        buffer.writeDouble(payload.overviewCenterY);
        buffer.writeDouble(payload.localCenterXAu);
        buffer.writeDouble(payload.localCenterYAu);
        buffer.writeVarInt(payload.lockedPlanetSystem);
        buffer.writeVarInt(payload.lockedPlanetIndex);
        buffer.writeVarInt(payload.locallySelectedSystem);
        buffer.writeVarInt(payload.locallySelectedPlanet);
        buffer.writeVarInt(payload.selectedBody);
        buffer.writeVarInt(payload.selectedMoonIndex);
        buffer.writeUtf(payload.selectedSatelliteUuid == null ? "" : payload.selectedSatelliteUuid, 36);
        buffer.writeVarInt(payload.overviewReturnSystem);
        buffer.writeVarInt(payload.catalogScroll);
        buffer.writeBoolean(payload.catalogCollapsed);
    }

    private static ObservatoryScreenStatePayload read(RegistryFriendlyByteBuf buffer) {
        return new ObservatoryScreenStatePayload(
                buffer.readVarInt(),
                buffer.readBoolean(),
                buffer.readVarInt(),
                buffer.readVarInt(),
                buffer.readDouble(),
                buffer.readDouble(),
                buffer.readDouble(),
                buffer.readDouble(),
                buffer.readDouble(),
                buffer.readDouble(),
                buffer.readVarInt(),
                buffer.readVarInt(),
                buffer.readVarInt(),
                buffer.readVarInt(),
                buffer.readVarInt(),
                buffer.readVarInt(),
                buffer.readUtf(36),
                buffer.readVarInt(),
                buffer.readVarInt(),
                buffer.readBoolean()
        );
    }
}
