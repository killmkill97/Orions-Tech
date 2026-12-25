package dev.oriontech.neoforge.databank;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.api.rdu.RduStack;
import dev.oriontech.neoforge.heat.ThermalBody;
import dev.oriontech.neoforge.registry.ModDataBank;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class DataBankMenu extends AbstractContainerMenu {
    static final int ROWS = 5, PAGE = 0, SELECT = 1, MAINTAIN = 2, TARGET = 3;
    private final BlockEntity source;
    private final Player viewer;
    private DataBank observed;
    private int version = -1, page, revision;
    private List<RduStack> keys = List.of();
    CompoundTag view = new CompoundTag();

    public DataBankMenu(int id, BlockEntity source, Player viewer) {
        super(ModDataBank.MENU.get(), id);
        this.source = source;
        this.viewer = viewer;
    }

    @Override public boolean stillValid(Player player) {
        return source == null || !source.isRemoved() && player.level() == source.getLevel()
                && player.canInteractWithBlock(source.getBlockPos(), 4);
    }
    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }

    private DataBank bank() {
        return source instanceof DataAccessHatch.Entity port ? port.bank
                : source instanceof ApiMachineControllerBlockEntity controller ? controller.bank : null;
    }

    private void update(ServerPlayer player) {
        var bank = bank();
        if (bank != observed || bank != null && version != bank.version) {
            observed = bank;
            version = bank == null ? -1 : bank.version;
            keys = bank == null ? List.of() : List.copyOf(bank.sources());
            revision++;
        }
        page = Math.min(page, Math.max(0, (keys.size() - 1) / ROWS));
        var tag = new CompoundTag();
        tag.putInt("Revision", revision);
        tag.putInt("Page", page);
        tag.putInt("Size", keys.size());
        tag.putString("Status", bank == null ? "offline" : bank.status);
        if (source instanceof DataAccessHatch.Entity port) {
            tag.putBoolean("Port", true);
            tag.putBoolean("Output", port.output());
            tag.putBoolean("Maintain", port.maintain);
            tag.putLong("Target", port.target);
            if (port.selected != null) tag.put("Selected", DataBank.write(port.selected));
        } else if (source instanceof ApiMachineControllerBlockEntity controller) {
            tag.putBoolean("Formed", controller.isFormed() && bank.formed());
            tag.putInt("Power", bank.demand());
            tag.putDouble("Temperature", controller.thermal.body.temperature());
            tag.putDouble("Rate", controller.thermal.generated / (double)ThermalBody.UNIT);
        }
        var rows = new ListTag();
        for (int i = page * ROWS; i < Math.min(keys.size(), (page + 1) * ROWS); i++) {
            var key = keys.get(i);
            var row = DataBank.write(key.withAmount(bank.count(key)));
            row.putInt("Used", bank.used(key.type()));
            rows.add(row);
        }
        tag.put("Rows", rows);
        if (!tag.equals(view)) {
            view = tag;
            PacketDistributor.sendToPlayer(player, new View(containerId, tag));
        }
    }

    @Override public void broadcastChanges() {
        super.broadcastChanges();
        if (viewer instanceof ServerPlayer player && player.containerMenu == this) update(player);
    }

    private void change(ServerPlayer player, Change change) {
        if (!stillValid(player)) return;
        if (change.value < 0 || change.action != TARGET && change.value > Integer.MAX_VALUE) return;
        int value = (int)change.value;
        if (change.action == PAGE) {
            if (value <= (keys.size() - 1) / ROWS) page = value;
        } else if (!player.isSpectator() && player.mayBuild() && source instanceof DataAccessHatch.Entity port && port.output()) {
            switch (change.action) {
                case SELECT -> {
                    if (value >= keys.size() || change.revision != revision || bank() != observed
                            || observed == null || observed.count(keys.get(value)) == 0) return;
                    port.selected = keys.get(value);
                }
                case MAINTAIN -> port.maintain = value != 0;
                case TARGET -> port.target = change.value;
                default -> { return; }
            }
            port.setChanged();
            port.wake();
        }
        update(player);
    }

    private record View(int menu, CompoundTag tag) implements CustomPacketPayload {
        static final Type<View> TYPE = new Type<>(ResourceLocation.parse("orionstech:data_bank_view"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of(
                (b,p) -> { b.writeVarInt(p.menu); b.writeNbt(p.tag); }, b -> new View(b.readVarInt(), b.readNbt()));
        @Override public Type<View> type() { return TYPE; }
    }
    record Change(int menu, int action, long value, int revision) implements CustomPacketPayload {
        static final Type<Change> TYPE = new Type<>(ResourceLocation.parse("orionstech:data_bank_change"));
        static final StreamCodec<RegistryFriendlyByteBuf, Change> CODEC = StreamCodec.of(
                (b,p) -> { b.writeVarInt(p.menu); b.writeVarInt(p.action); b.writeVarLong(p.value); b.writeVarInt(p.revision); },
                b -> new Change(b.readVarInt(), b.readVarInt(), b.readVarLong(), b.readVarInt()));
        @Override public Type<Change> type() { return TYPE; }
    }
    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("2");
        registrar.playToClient(View.TYPE, View.CODEC, (p,c) -> c.enqueueWork(() -> {
            if (c.player().containerMenu instanceof DataBankMenu menu && menu.containerId == p.menu) menu.view = p.tag;
        }));
        registrar.playToServer(Change.TYPE, Change.CODEC, (p,c) -> c.enqueueWork(() -> {
            if (c.player() instanceof ServerPlayer player && player.containerMenu instanceof DataBankMenu menu
                    && menu.containerId == p.menu) menu.change(player, p);
        }));
    }
}
