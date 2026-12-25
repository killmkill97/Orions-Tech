package dev.spacedcore.network;

import dev.spacedcore.rocket.FreightTraffic;
import dev.spacedcore.rocket.RocketFacilityMenu;
import java.util.List;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** A bounded page of telemetry, never inventories, remote chunks or rocket NBT. */
public record RocketTrafficPayload(int menu, int page, int pages, int total, List<FreightTraffic.Row> rows) implements CustomPacketPayload {
    public static final int PAGE_SIZE = 4;
    private static final Type<RocketTrafficPayload> TYPE = new Type<>(ResourceLocation.parse("orionstech:rocket_traffic"));
    private static final StreamCodec<RegistryFriendlyByteBuf, FreightTraffic.Row> ROW = StreamCodec.of(
            (b, r) -> { UUIDUtil.STREAM_CODEC.encode(b, r.rocket()); b.writeBoolean(r.incoming()); b.writeVarLong(r.seconds()); b.writeEnum(r.phase()); },
            b -> new FreightTraffic.Row(UUIDUtil.STREAM_CODEC.decode(b), b.readBoolean(), b.readVarLong(), b.readEnum(FreightTraffic.Phase.class)));
    public static final StreamCodec<RegistryFriendlyByteBuf, RocketTrafficPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RocketTrafficPayload::menu, ByteBufCodecs.VAR_INT, RocketTrafficPayload::page,
            ByteBufCodecs.VAR_INT, RocketTrafficPayload::pages, ByteBufCodecs.VAR_INT, RocketTrafficPayload::total,
            ROW.apply(ByteBufCodecs.list(PAGE_SIZE)), RocketTrafficPayload::rows, RocketTrafficPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static void register(PayloadRegistrar r) {
        r.playToClient(TYPE, CODEC, (p, c) -> c.enqueueWork(() -> {
            if (c.player().containerMenu instanceof RocketFacilityMenu menu && menu.containerId == p.menu) menu.receiveTraffic(p);
        }));
    }
}
