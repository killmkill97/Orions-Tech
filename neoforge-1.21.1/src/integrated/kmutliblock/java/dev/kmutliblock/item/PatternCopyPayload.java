package dev.kmutliblock.item;

import dev.kmutliblock.Kmutliblock;
import dev.kmutliblock.client.MultiblockToolClientEvents;
import java.util.Arrays;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Pattern text must never be serialized into the NBT string of a system chat packet. */
public record PatternCopyPayload(UUID transfer, int total, int offset, byte[] bytes) implements CustomPacketPayload {
    public static final int CHUNK_BYTES = 32 * 1024;
    public static final int MAX_BYTES = 16 * 1024 * 1024;
    private static final Type<PatternCopyPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Kmutliblock.MOD_ID, "multiblock_pattern_copy"));
    static final StreamCodec<RegistryFriendlyByteBuf, PatternCopyPayload> CODEC = StreamCodec.of(
            (buf, part) -> {
                buf.writeUUID(part.transfer);
                buf.writeVarInt(part.total);
                buf.writeVarInt(part.offset);
                buf.writeByteArray(part.bytes);
            },
            buf -> new PatternCopyPayload(buf.readUUID(), buf.readVarInt(), buf.readVarInt(),
                    buf.readByteArray(CHUNK_BYTES)));

    @Override
    public Type<PatternCopyPayload> type() {
        return TYPE;
    }

    static void send(ServerPlayer player, byte[] json) {
        UUID transfer = UUID.randomUUID();
        for (int offset = 0; offset < json.length; offset += CHUNK_BYTES) {
            byte[] chunk = Arrays.copyOfRange(json, offset, Math.min(offset + CHUNK_BYTES, json.length));
            PacketDistributor.sendToPlayer(player, new PatternCopyPayload(transfer, json.length, offset, chunk));
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (part, context) ->
                context.enqueueWork(() -> MultiblockToolClientEvents.receivePattern(part)));
    }
}
