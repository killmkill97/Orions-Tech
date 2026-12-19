package dev.spacedcore.network;

import dev.spacedcore.SpacedCore;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client request to change only the display name of an extrasolar body. */
public record RenameCelestialPayload(
        int systemIndex,
        int bodyType,
        int planetIndex,
        int moonIndex,
        String customName,
        String satelliteUuid
) implements CustomPacketPayload {
    public static final int STAR = 0;
    public static final int PLANET = 1;
    public static final int MOON = 2;
    public static final int SATELLITE = 3;

    public static final Type<RenameCelestialPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "rename_celestial")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, RenameCelestialPayload> STREAM_CODEC =
            StreamCodec.of(RenameCelestialPayload::write, RenameCelestialPayload::read);

    public RenameCelestialPayload(
            int systemIndex,
            int bodyType,
            int planetIndex,
            int moonIndex,
            String customName
    ) {
        this(systemIndex, bodyType, planetIndex, moonIndex, customName, "");
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(RegistryFriendlyByteBuf buffer, RenameCelestialPayload payload) {
        buffer.writeVarInt(payload.systemIndex);
        buffer.writeVarInt(payload.bodyType);
        buffer.writeVarInt(payload.planetIndex + 1);
        buffer.writeVarInt(payload.moonIndex + 1);
        buffer.writeUtf(payload.customName, 64);
        buffer.writeUtf(payload.satelliteUuid, 36);
    }

    private static RenameCelestialPayload read(RegistryFriendlyByteBuf buffer) {
        return new RenameCelestialPayload(
                buffer.readVarInt(),
                buffer.readVarInt(),
                buffer.readVarInt() - 1,
                buffer.readVarInt() - 1,
                buffer.readUtf(64),
                buffer.readUtf(36)
        );
    }
}
