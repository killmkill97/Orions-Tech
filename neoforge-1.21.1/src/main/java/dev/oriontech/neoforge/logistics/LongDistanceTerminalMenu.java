package dev.oriontech.neoforge.logistics;

import dev.oriontech.neoforge.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/** 터미널 상태와 통합형의 연결 해제 버튼만 제공한다. */
public final class LongDistanceTerminalMenu extends AbstractContainerMenu {
    private final BlockPos pos;
    private final LongDistanceKind kind;
    private final LongDistanceTerminalBlockEntity terminal;
    public static final int UNLINK = 0;
    private final SimpleContainerData data = new SimpleContainerData(7);
    private final Player owner;

    public LongDistanceTerminalMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, inventory, buffer.readBlockPos());
    }
    public LongDistanceTerminalMenu(int id, Inventory inventory, BlockPos pos) {
        super(ModMenus.LONG_DISTANCE_TERMINAL.get(), id);
        this.pos = pos;
        this.owner = inventory.player;
        var state = inventory.player.level().getBlockState(pos);
        this.kind = state.getBlock() instanceof LongDistanceTerminalBlock block ? block.kind() : LongDistanceKind.FLUID;
        this.terminal = inventory.player.level().getBlockEntity(pos) instanceof LongDistanceTerminalBlockEntity be ? be : null;
        addDataSlots(data);
        refresh();
    }
    private void refresh() {
        if (!(owner.level() instanceof ServerLevel level)) return;
        var network = LongDistanceNetworkData.get(level, kind);
        var ends = network.networkAt(pos).terminals();
        data.set(5, ends.size());
        data.set(6, network.overloaded(level, pos) ? 1 : 0);
        BlockPos peer;
        if (integrated()) {
            peer = network.partner(pos);
            if (peer == null) { data.set(0, 6); return; }
        } else {
            if (ends.size() != 2) { data.set(0, Math.min(3, ends.size())); return; }
            peer = ends.get(0).equals(pos) ? ends.get(1) : ends.get(0);
        }
        data.set(1, peer.getX()); data.set(2, peer.getY()); data.set(3, peer.getZ());
        data.set(4, (int)Math.round(Math.sqrt(pos.distSqr(peer))));
        if (data.get(6) == 0 && level.hasChunkAt(peer) && network.overloaded(level, peer)) data.set(6, 2);
        if (integrated() && !network.connected(pos, peer)) data.set(0, 7);
        else if (!level.hasChunkAt(peer)) data.set(0, 2);
        else data.set(0, LongDistanceTerminalBlock.isTerminal(level.getBlockState(peer), kind) ? 4 : 5);
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (button != UNLINK || !integrated() || player != owner || player.containerMenu != this
                || !(player.level() instanceof ServerLevel level) || !stillValid(player)
                || !player.mayBuild() || player.isSpectator() || !level.mayInteract(player, pos)) return false;
        boolean removed = LongDistanceNetworkData.get(level, kind).unlink(level, pos);
        if (removed) broadcastChanges();
        return removed;
    }

    @Override public void broadcastChanges() {
        refresh(); super.broadcastChanges();
    }
    @Override public boolean stillValid(Player player) {
        return player.level().isLoaded(pos) && pos.distToCenterSqr(player.getX(), player.getY(), player.getZ()) < 64
                && terminal != null && !terminal.isRemoved() && player.level().getBlockEntity(pos) == terminal
                && LongDistanceTerminalBlock.isTerminal(player.level().getBlockState(pos), kind);
    }
    public int value(int index) { return data.get(index); }
    public boolean items() { return kind.items(); }
    public boolean integrated() { return kind == LongDistanceKind.INTEGRATED; }
    public boolean hasPeer() {
        int status = value(0);
        return status == 2 || status == 4 || status == 5 || status == 7;
    }
    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
}
