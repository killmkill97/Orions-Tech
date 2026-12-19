package dev.oriontech.neoforge.tank;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record SelectTankFluidPayload(int containerId, ResourceLocation fluid) implements CustomPacketPayload {
    public static final Type<SelectTankFluidPayload> TYPE = new Type<>(ResourceLocation.parse("orionstech:select_tank_fluid"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SelectTankFluidPayload> CODEC = StreamCodec.of(
            (buffer, payload) -> { buffer.writeVarInt(payload.containerId); buffer.writeResourceLocation(payload.fluid); },
            buffer -> new SelectTankFluidPayload(buffer.readVarInt(), buffer.readResourceLocation()));
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player().containerMenu instanceof FluidTankMenu menu && menu.containerId == payload.containerId) {
                menu.selectFluid(context.player(), payload.fluid);
            }
        }));
    }
}
