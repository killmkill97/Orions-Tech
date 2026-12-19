package dev.kmutliblock.item;

import dev.kmutliblock.Kmutliblock;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Keep clears and manual edits ordered with the connected selector's incremental results. */
public record SelectionSync(ResourceLocation dimension, Action action, long[] positions) implements CustomPacketPayload {
    enum Action { ADD, REMOVE, CLEAR, AREA }

    private static final Type<SelectionSync> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Kmutliblock.MOD_ID, "multiblock_selection"));
    private static final StreamCodec<RegistryFriendlyByteBuf, SelectionSync> CODEC = StreamCodec.of(
            (buf, packet) -> {
                buf.writeResourceLocation(packet.dimension);
                buf.writeEnum(packet.action);
                buf.writeLongArray(packet.positions);
            },
            buf -> new SelectionSync(buf.readResourceLocation(), buf.readEnum(Action.class),
                    buf.readLongArray(null, ConnectedScan.SLICE)));

    @Override
    public Type<SelectionSync> type() {
        return TYPE;
    }

    static void send(ServerPlayer player, Action action, long... positions) {
        PacketDistributor.sendToPlayer(player, new SelectionSync(player.level().dimension().location(), action, positions));
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, context) ->
                context.enqueueWork(() -> MultiblockSelection.apply(context.player(), packet)));
    }
}
