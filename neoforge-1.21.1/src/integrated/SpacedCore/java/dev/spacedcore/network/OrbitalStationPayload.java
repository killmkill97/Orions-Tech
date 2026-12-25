package dev.spacedcore.network;

import dev.spacedcore.menu.ObservatoryMenu;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Only the visible page is synchronized. Clients can choose a listed ID, never supply coordinates. */
public record OrbitalStationPayload(int containerId, ResourceLocation orbit, int page, int pages, List<Row> rows)
        implements CustomPacketPayload {
    public static final int PAGE_SIZE = 3;

    public record Row(UUID id, BlockPos position, String name, boolean dock) {
        private static final StreamCodec<RegistryFriendlyByteBuf, Row> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Row::id, BlockPos.STREAM_CODEC, Row::position,
                ByteBufCodecs.stringUtf8(64), Row::name, ByteBufCodecs.BOOL, Row::dock, Row::new);
    }

    private static final Type<OrbitalStationPayload> TYPE = new Type<>(ResourceLocation.parse("orionstech:orbital_stations"));
    private static final StreamCodec<RegistryFriendlyByteBuf, OrbitalStationPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, OrbitalStationPayload::containerId, ResourceLocation.STREAM_CODEC, OrbitalStationPayload::orbit,
            ByteBufCodecs.VAR_INT, OrbitalStationPayload::page, ByteBufCodecs.VAR_INT, OrbitalStationPayload::pages,
            Row.CODEC.apply(ByteBufCodecs.list(PAGE_SIZE)), OrbitalStationPayload::rows, OrbitalStationPayload::new);

    @Override public Type<OrbitalStationPayload> type() { return TYPE; }

    public record Action(int containerId, int step, UUID station) implements CustomPacketPayload {
        private static final Type<Action> TYPE = new Type<>(ResourceLocation.parse("orionstech:orbital_station_action"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Action::containerId, ByteBufCodecs.VAR_INT, Action::step,
                UUIDUtil.STREAM_CODEC, Action::station, Action::new);
        @Override public Type<Action> type() { return TYPE; }
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToClient(TYPE, CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player().containerMenu instanceof ObservatoryMenu menu && menu.containerId == payload.containerId) {
                menu.receiveStations(payload);
            }
        }));
        registrar.playToServer(Action.TYPE, Action.CODEC, (action, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player && player.containerMenu instanceof ObservatoryMenu menu
                    && menu.containerId == action.containerId) menu.stationAction(player, action);
        }));
    }
}
