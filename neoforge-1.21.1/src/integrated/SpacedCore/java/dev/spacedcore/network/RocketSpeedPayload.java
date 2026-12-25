package dev.spacedcore.network;

import dev.spacedcore.SpacedCore;
import dev.spacedcore.rocket.RocketSpeed;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record RocketSpeedPayload(int containerId, String speed) implements CustomPacketPayload {
    public static final Type<RocketSpeedPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "rocket_speed"));
    public static final StreamCodec<io.netty.buffer.ByteBuf, RocketSpeedPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RocketSpeedPayload::containerId,
            ByteBufCodecs.stringUtf8(RocketSpeed.MAX_LENGTH), RocketSpeedPayload::speed,
            RocketSpeedPayload::new);

    @Override public Type<RocketSpeedPayload> type() { return TYPE; }
}
