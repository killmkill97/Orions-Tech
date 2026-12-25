package dev.spacedcore.snet;

import dev.spacedcore.registry.NFContent;
import dev.spacedcore.space.SpaceSavedData;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class MissionMenu extends AbstractContainerMenu {
    public static final int CLEAR_FILTERS = 9;
    public static final int ROWS = 5;
    private final MissionStation station;
    private final Player viewer;
    private int page, tab;
    private List<String> visibleFilters = List.of();
    private long nextSync;
    private View view;

    public MissionMenu(int id, Inventory inventory) { this(id, inventory, null); }
    MissionMenu(int id, Inventory inventory, MissionStation station) {
        super(NFContent.MISSION_MENU.get(), id);
        this.station = station;
        viewer = inventory.player;
    }

    public record View(int container, int tab, int page, int pages, boolean enabled, boolean cleanup, int policy, int limit, int priority, boolean force,
                       Component summary, List<Component> rows) implements CustomPacketPayload {
        private static final Type<View> TYPE = new Type<>(ResourceLocation.parse("orionstech:s_net_view"));
        @Override public Type<View> type() { return TYPE; }

        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(container).writeByte(tab);
            buf.writeVarInt(page);
            buf.writeVarInt(pages);
            buf.writeBoolean(enabled).writeBoolean(cleanup).writeByte(policy);
            buf.writeVarInt(limit).writeInt(priority).writeBoolean(force);
            ComponentSerialization.STREAM_CODEC.encode(buf, summary);
            buf.writeByte(rows.size());
            for (var row : rows) ComponentSerialization.STREAM_CODEC.encode(buf, row);
        }

        private static View read(RegistryFriendlyByteBuf buf) {
            int container = buf.readVarInt(), tab = buf.readUnsignedByte(), page = buf.readVarInt(), pages = buf.readVarInt();
            boolean enabled = buf.readBoolean(), cleanup = buf.readBoolean();
            int policy = buf.readUnsignedByte();
            int limit = buf.readVarInt(), priority = buf.readInt();
            boolean force = buf.readBoolean();
            var summary = ComponentSerialization.STREAM_CODEC.decode(buf);
            int size = buf.readUnsignedByte();
            if (size > ROWS) throw new IllegalArgumentException("Too many S-Net rows");
            var rows = new ArrayList<Component>(size);
            for (int i = 0; i < size; i++) rows.add(ComponentSerialization.STREAM_CODEC.decode(buf));
            return new View(container, tab, page, pages, enabled, cleanup, policy, limit, priority, force, summary, rows);
        }
    }

    public record Setting(int menu, boolean priority, int value) implements CustomPacketPayload {
        static final Type<Setting> TYPE = new Type<>(ResourceLocation.parse("orionstech:mission_setting"));
        @Override public Type<Setting> type() { return TYPE; }
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToServer(Setting.TYPE, StreamCodec.<RegistryFriendlyByteBuf, Setting>of(
                (buf,p) -> buf.writeVarInt(p.menu).writeBoolean(p.priority).writeInt(p.value),
                buf -> new Setting(buf.readVarInt(), buf.readBoolean(), buf.readInt())),
                (p,ctx) -> ctx.enqueueWork(() -> {
                    var player = ctx.player();
                    if (player.isSpectator() || !player.mayBuild() || !(player.containerMenu instanceof MissionMenu m)
                            || m.containerId != p.menu || m.station == null || !m.stillValid(player)) return;
                    if (p.priority) m.station.priority = Math.clamp(p.value, -999, 999);
                    else m.station.scanLimit = Math.clamp(p.value, 0, 1024);
                    m.station.setChanged();
                    m.nextSync = 0;
                }));
        registrar.playToClient(View.TYPE, StreamCodec.of((buf, view) -> view.write(buf), View::read),
                (packet, ctx) -> ctx.enqueueWork(() -> {
                    if (ctx.player().containerMenu instanceof MissionMenu menu && menu.containerId == packet.container) menu.view = packet;
                }));
    }

    public View view() { return view; }
    public static Component label(String key, Object... args) { return Component.translatable("screen.orionstech.snet." + key, args); }
    private static String pos(BlockPos pos) { return pos.toShortString(); }

    @Override public boolean stillValid(Player player) {
        return station == null ? player.level().isClientSide
                : station.getLevel() == player.level() && !station.isRemoved() && player.canInteractWithBlock(station.getBlockPos(), 4);
    }

    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (station == null || viewer != player || !stillValid(player)) return false;
        if (button >= 0 && button < 4) {
            tab = button;
            page = 0;
        } else if (button == 4) page = Math.max(0, page - 1);
        else if (button == 5) page++;
        else {
            if (player.isSpectator() || !player.mayBuild()) return false;
            if (button == 16) station.force = !station.force;
            else if (button == 6) station.enabled = !station.enabled;
            else if (button == 7) station.cleanup = !station.cleanup;
            else if (button == 8) {
                var modes = MissionStation.Policy.values();
                station.policy = modes[(station.policy.ordinal() + 1) % modes.length];
            } else if (tab == 3 && button == CLEAR_FILTERS && !player.isSpectator()) {
                station.blocked.clear();
            } else if (tab == 3 && button >= 10 && button - 10 < visibleFilters.size()) {
                var type = visibleFilters.get(button - 10);
                if (!station.blocked.remove(type)) station.blocked.add(type);
            } else return false;
            station.setChanged();
        }
        nextSync = 0;
        return true;
    }

    @Override public void broadcastChanges() {
        super.broadcastChanges();
        if (!(viewer instanceof ServerPlayer player) || station == null || !stillValid(player)) return;
        var server = player.serverLevel();
        if (server.getGameTime() < nextSync) return;
        nextSync = server.getGameTime() + 20;
        var current = snapshot(server);
        if (!current.equals(view)) {
            view = current;
            PacketDistributor.sendToPlayer(player, view);
        }
    }

    private View snapshot(ServerLevel server) {
        var net = SNet.at(server, station.getBlockPos());
        var belt = SpaceSavedData.asteroidBelt(server);
        var scopes = MissionStation.observatories(server, net);
        var summary = label("summary", scopes.size(), net.assemblers.size(), net.towers.size(), net.stations.size());
        List<Component> rows = new ArrayList<>();
        visibleFilters = List.of();
        if (tab == 0) {
            for (var dock : MissionStation.fleet(server, net)) {
                var rocket = dock.rocket();
                String name = dock.name().isBlank() ? pos(dock.pos()) : dock.name();
                var target = rocket == null ? null : rocket.miningTarget();
                String code = target == null ? "" : "  #" + target.toString().substring(0, 8).toUpperCase(Locale.ROOT);
                rows.add(label("dock", name, label(rocket == null ? "empty" : rocket.dispatchStatus(station.force)), code));
            }
        } else if (tab == 1) {
            for (var obs : scopes) rows.add(label("scope", pos(obs.getBlockPos()), label(obs.missionStatus())));
            for (var tower : net.towers) rows.add(label("tower", pos(tower)));
        } else if (tab == 2) {
            var assigned = belt.assigned();
            for (var body : belt.bodies()) {
                if (!body.scanned()) rows.add(label("unknown", body.code()));
                else {
                    String state = body.exhausted() ? "depleted" : assigned.contains(body.id()) ? "assigned"
                            : station.blocked.contains(body.type().id()) ? "blocked" : "waiting";
                    rows.add(label("target", body.code(), body.type().id(), Math.ceilDiv(100L * body.remaining(), body.total()), label(state)));
                }
            }
        } else {
            var filters = station.filters(belt);
            for (var type : filters) rows.add(label("filter", type, label(station.blocked.contains(type) ? "blocked" : "allowed")));
            visibleFilters = slice(filters);
        }
        int pages = Math.max(1, Math.ceilDiv(rows.size(), ROWS));
        return new View(containerId, tab, Math.min(page, pages - 1), pages, station.enabled, station.cleanup,
                station.policy.ordinal(), station.scanLimit, station.priority, station.force, summary, slice(rows));
    }

    private <T> List<T> slice(List<T> entries) {
        page = Math.min(page, Math.max(0, (entries.size() - 1) / ROWS));
        int start = page * ROWS;
        return List.copyOf(entries.subList(start, Math.min(start + ROWS, entries.size())));
    }
}
