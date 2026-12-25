package dev.oriontech.neoforge.disassembler;

import dev.oriontech.neoforge.disassembler.DisassemblerSettings.Action;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record DisassemblerPayload(Action action) implements CustomPacketPayload {
    public static final Type<DisassemblerPayload> TYPE = new Type<>(ResourceLocation.parse("orionstech:disassembler_settings"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DisassemblerPayload> CODEC = StreamCodec.of(
            (buf, packet) -> buf.writeEnum(packet.action), buf -> new DisassemblerPayload(buf.readEnum(Action.class)));
    @Override public Type<?> type() { return TYPE; }

    public static void sync(ServerPlayer player, boolean open) {
        PacketDistributor.sendToPlayer(player, new Sync(DisassemblerSettings.read(player), open));
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(TYPE, CODEC, (packet, context) -> context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || player.isSpectator() || !player.isAlive()
                    || !MatterDisassemblerRuntime.hasDevice(player)) return;
            if (packet.action != Action.GUI) DisassemblerSettings.read(player).toggle(packet.action).save(player);
            sync(player, packet.action == Action.GUI);
        }));
        registrar.playToClient(Sync.TYPE, Sync.CODEC, (packet, context) ->
                context.enqueueWork(() -> dev.oriontech.neoforge.client.DisassemblerClient.accept(packet)));
    }

    public record Sync(DisassemblerSettings settings, boolean open) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(ResourceLocation.parse("orionstech:disassembler_sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.of(
                (buf, packet) -> buf.writeByte(packet.settings.flags()).writeBoolean(packet.open),
                buf -> new Sync(DisassemblerSettings.decode(buf.readUnsignedByte()), buf.readBoolean()));
        @Override public Type<?> type() { return TYPE; }
    }
}
