package dev.spacedcore.network;

import dev.spacedcore.menu.ObservatoryMenu;
import dev.spacedcore.rocket.AsteroidMission;
import dev.spacedcore.rocket.AsteroidMission.Flight;
import dev.spacedcore.space.AsteroidBelt;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Menu-scoped snapshots. Unscanned composition stays on the server. */
public record AsteroidPayload(int containerId, int limit, List<Entry> entries) implements CustomPacketPayload {
    public record Yield(Item item, double chance, int count) { }
    public record Entry(UUID id, String type, String size, int remaining, int total, List<Yield> drops) {
        public boolean scanned() { return !type.isEmpty(); }
        public String code() { return id.toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT); }

        public static Entry from(AsteroidBelt.Body body) {
            return body.scanned()
                    ? new Entry(body.id(), body.type().id(), body.size(), body.remaining(), body.total(),
                        body.type().drops().stream().map(d -> new Yield(d.material(), d.chance(), d.count())).toList())
                    : new Entry(body.id(), "", "", 0, 0, List.of());
        }
    }

    private static final Type<AsteroidPayload> TYPE = new Type<>(ResourceLocation.parse("orionstech:asteroid_catalog"));
    @Override public Type<AsteroidPayload> type() { return TYPE; }

    public static final int SEARCH = 0, SCAN = 1, LINK = 2, DELETE = 3, RECALL = 4,
            DELETE_SCANNED = 5, PIN = 6, UNPIN = 7;

    public record Flights(int containerId, List<Flight> entries) implements CustomPacketPayload {
        private static final Type<Flights> TYPE = new Type<>(ResourceLocation.parse("orionstech:asteroid_flights"));
        @Override public Type<Flights> type() { return TYPE; }

        private static void write(RegistryFriendlyByteBuf buf, Flights packet) {
            buf.writeVarInt(packet.containerId);
            buf.writeVarInt(packet.entries.size());
            for (var flight : packet.entries) {
                buf.writeUUID(flight.id());
                buf.writeUUID(flight.target());
                buf.writeEnum(flight.stage());
                buf.writeVarLong(flight.travelTicks());
                buf.writeVarLong(flight.distance());
                buf.writeResourceKey(flight.origin());
            }
        }

        private static Flights read(RegistryFriendlyByteBuf buf) {
            int container = buf.readVarInt(), count = buf.readVarInt();
            if (count < 0 || count > 4096) throw new IllegalArgumentException("Invalid flight count");
            var flights = new ArrayList<Flight>(count);
            for (int i = 0; i < count; i++) {
                flights.add(new Flight(buf.readUUID(), buf.readUUID(), buf.readEnum(AsteroidMission.Stage.class),
                        Math.max(1L, buf.readVarLong()), buf.readVarLong(), buf.readResourceKey(Registries.DIMENSION)));
            }
            return new Flights(container, List.copyOf(flights));
        }
    }
    public record Filters(int containerId, List<String> available, List<String> pinned) implements CustomPacketPayload {
        private static final Type<Filters> TYPE = new Type<>(ResourceLocation.parse("orionstech:asteroid_filters"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Filters> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Filters::containerId,
                ByteBufCodecs.stringUtf8(32).apply(ByteBufCodecs.list(4096)), Filters::available,
                ByteBufCodecs.stringUtf8(32).apply(ByteBufCodecs.list(4096)), Filters::pinned, Filters::new);
        @Override public Type<Filters> type() { return TYPE; }
    }

    public record Action(int containerId, int operation, UUID id, String typeId) implements CustomPacketPayload {
        public Action(int containerId, int operation, UUID id) {
            this(containerId, operation, id, "");
        }
        private static final Type<Action> TYPE = new Type<>(ResourceLocation.parse("orionstech:asteroid_action"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Action::containerId, ByteBufCodecs.VAR_INT, Action::operation,
                UUIDUtil.STREAM_CODEC, Action::id, ByteBufCodecs.stringUtf8(32), Action::typeId, Action::new);
        @Override public Type<Action> type() { return TYPE; }
    }

    /** The menu receives full entries on discovery/scan/delete. Mining only changes the remaining count. */
    public record Remaining(int containerId, List<Change> changes) implements CustomPacketPayload {
        public record Change(UUID id, int remaining) {
            private static final StreamCodec<RegistryFriendlyByteBuf, Change> CODEC = StreamCodec.composite(
                    UUIDUtil.STREAM_CODEC, Change::id, ByteBufCodecs.VAR_INT, Change::remaining, Change::new);
        }
        private static final Type<Remaining> TYPE = new Type<>(ResourceLocation.parse("orionstech:asteroid_remaining"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Remaining> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Remaining::containerId, Change.CODEC.apply(ByteBufCodecs.list(1024)),
                Remaining::changes, Remaining::new);

        @Override public Type<Remaining> type() { return TYPE; }
    }

    public AsteroidPayload withRemaining(Remaining packet) {
        var byId = new java.util.HashMap<UUID, Integer>();
        for (var change : packet.changes()) byId.put(change.id(), change.remaining());
        var updated = new ArrayList<Entry>(entries.size());
        for (Entry entry : entries) {
            var left = byId.get(entry.id);
            updated.add(left == null || left < 0 || left > entry.total ? entry
                    : new Entry(entry.id, entry.type, entry.size, left, entry.total, entry.drops));
        }
        return new AsteroidPayload(containerId, limit, updated);
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToClient(Filters.TYPE, Filters.CODEC, (packet, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player().containerMenu instanceof ObservatoryMenu menu && menu.containerId == packet.containerId) {
                menu.updateFilters(packet);
            }
        }));
        registrar.playToClient(Flights.TYPE, StreamCodec.of(Flights::write, Flights::read),
                (packet, ctx) -> ctx.enqueueWork(() -> {
                    if (ctx.player().containerMenu instanceof ObservatoryMenu menu && menu.containerId == packet.containerId) {
                        menu.updateFlights(packet.entries, ctx.player().level().getGameTime());
                    }
                }));
        registrar.playToClient(Remaining.TYPE, Remaining.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player().containerMenu instanceof ObservatoryMenu menu && menu.containerId == payload.containerId) {
                menu.updateAsteroids(menu.asteroids().withRemaining(payload));
            }
        }));
        registrar.playToClient(TYPE, StreamCodec.of(AsteroidPayload::write, AsteroidPayload::read),
                (payload, ctx) -> ctx.enqueueWork(() -> {
                    if (ctx.player().containerMenu instanceof ObservatoryMenu menu && menu.containerId == payload.containerId) {
                        menu.updateAsteroids(payload);
                    }
                }));
        registrar.playToServer(Action.TYPE, Action.CODEC, (action, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer player && !player.isSpectator()
                    && player.containerMenu instanceof ObservatoryMenu menu
                    && menu.containerId == action.containerId && menu.stillValid(player)) {
                menu.asteroidAction(player, action);
            }
        }));
    }

    private static void write(RegistryFriendlyByteBuf buf, AsteroidPayload payload) {
        buf.writeVarInt(payload.containerId);
        buf.writeVarInt(payload.limit);
        buf.writeVarInt(payload.entries.size());
        for (Entry e : payload.entries) {
            buf.writeUUID(e.id);
            buf.writeUtf(e.type, 32);
            buf.writeUtf(e.size, 32);
            buf.writeVarInt(e.remaining);
            buf.writeVarInt(e.total);
            buf.writeVarInt(e.drops.size());
            for (Yield drop : e.drops) {
                buf.writeVarInt(Item.getId(drop.item));
                buf.writeDouble(drop.chance);
                buf.writeVarInt(drop.count);
            }
        }
    }

    private static AsteroidPayload read(RegistryFriendlyByteBuf buf) {
        int container = buf.readVarInt(), limit = buf.readVarInt(), count = buf.readVarInt();
        if (count < 0 || count > 1024) throw new IllegalArgumentException("Invalid asteroid count");
        var entries = new ArrayList<Entry>(count);
        for (int i = 0; i < count; i++) {
            UUID id = buf.readUUID();
            String type = buf.readUtf(32), size = buf.readUtf(32);
            int left = buf.readVarInt(), total = buf.readVarInt(), n = buf.readVarInt();
            if (n < 0 || n > 16) throw new IllegalArgumentException("Invalid asteroid composition");
            var drops = new ArrayList<Yield>(n);
            for (int j = 0; j < n; j++) drops.add(new Yield(Item.byId(buf.readVarInt()), buf.readDouble(), buf.readVarInt()));
            entries.add(new Entry(id, type, size, left, total, drops));
        }
        return new AsteroidPayload(container, limit, entries);
    }
}
