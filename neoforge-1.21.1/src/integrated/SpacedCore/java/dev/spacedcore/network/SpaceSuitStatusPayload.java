package dev.spacedcore.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server-authoritative suit life-support state used by the HUD. */
public record SpaceSuitStatusPayload(int saturation, int maximum, int oxygenMb, boolean hasSuit)
        implements CustomPacketPayload {
    public static final Type<SpaceSuitStatusPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath("orionstech", "space_suit_status")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, SpaceSuitStatusPayload> STREAM_CODEC =
            StreamCodec.of(SpaceSuitStatusPayload::write, SpaceSuitStatusPayload::read);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void write(RegistryFriendlyByteBuf buffer, SpaceSuitStatusPayload payload) {
        buffer.writeVarInt(payload.saturation());
        buffer.writeVarInt(payload.maximum());
        buffer.writeVarInt(payload.oxygenMb());
        buffer.writeBoolean(payload.hasSuit());
    }

    private static SpaceSuitStatusPayload read(RegistryFriendlyByteBuf buffer) {
        return new SpaceSuitStatusPayload(
                buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean()
        );
    }
}
