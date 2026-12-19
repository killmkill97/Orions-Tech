package dev.oriontech.neoforge.logistics;

import com.mojang.serialization.MapCodec;
import dev.oriontech.neoforge.registry.ModLongDistance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.ItemInteractionResult;

public final class LongDistanceTerminalBlock extends Block implements EntityBlock {
    private final LongDistanceKind kind;
    public LongDistanceTerminalBlock(Properties properties, LongDistanceKind kind) { super(properties); this.kind = kind; }
    public boolean carriesItems() { return kind.items(); }
    public LongDistanceKind kind() { return kind; }
    private static boolean isPipe(Block block) {
        return block instanceof LongDistancePipeBlock
                || block instanceof dev.oriontech.neoforge.itempipe.ItemPipeBlock
                || block instanceof dev.oriontech.neoforge.pipe.PipeBlock;
    }
    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos other, boolean moved) {
        if (!(level instanceof ServerLevel server)) return;
        // 새 파이프 설치 알림의 neighbor는 교체 전의 공기일 수 있다.
        if (!isPipe(neighbor) && (!server.hasChunkAt(other) || !isPipe(server.getBlockState(other).getBlock()))) return;
        LongDistanceNetworkData.get(server, kind).portsChanged(server, pos);
        server.scheduleTick(pos, this, 1);
    }

    @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        // 옛 월드의 중복 연결과 렌치로 변경한 면을 반영한다. 이웃 갱신 중에는 재귀 호출하지 않는다.
        for (var side : net.minecraft.core.Direction.values()) {
            var next = pos.relative(side);
            if (!level.hasChunkAt(next)) continue;
            var block = level.getBlockState(next).getBlock();
            if (block instanceof dev.oriontech.neoforge.itempipe.ItemPipeBlock)
                dev.oriontech.neoforge.itempipe.ItemPipeConnections.apply(level, next);
            else if (block instanceof dev.oriontech.neoforge.pipe.PipeBlock)
                dev.oriontech.neoforge.pipe.PipeConnections.apply(level, next);
        }
    }
    public static boolean isTerminal(BlockState state, boolean items) {
        return state.getBlock() instanceof LongDistanceTerminalBlock terminal
                && (items ? terminal.kind.items() : terminal.kind.fluids());
    }
    public static BlockPos loadedPeer(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos) || !(level.getBlockState(pos).getBlock() instanceof LongDistanceTerminalBlock block)) return null;
        return LongDistanceNetworkData.get(level, block.kind).loadedPeer(level, pos);
    }
    public static boolean isTerminal(BlockState state, LongDistanceKind kind) {
        return state.getBlock() instanceof LongDistanceTerminalBlock terminal && terminal.kind == kind;
    }
    @Override protected MapCodec<? extends Block> codec() { return simpleCodec(p -> new LongDistanceTerminalBlock(p, kind)); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LongDistanceTerminalBlockEntity(switch (kind) {
            case ITEM -> ModLongDistance.ITEM_TERMINAL_ENTITY.get();
            case FLUID -> ModLongDistance.FLUID_TERMINAL_ENTITY.get();
            case INTEGRATED -> ModLongDistance.INTEGRATED_TERMINAL_ENTITY.get();
        }, pos, state, kind);
    }
    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (oldState.is(this) || !(level instanceof ServerLevel server)) return;
        LongDistanceNetworkData data = LongDistanceNetworkData.get(server, kind);
        data.set(pos, true, true); data.topologyChanged(server, pos); level.updateNeighborsAt(pos, this);
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!state.is(next.getBlock()) && level instanceof ServerLevel server) {
            LongDistanceNetworkData data = LongDistanceNetworkData.get(server, kind);
            data.set(pos, true, false); data.topologyChanged(server, pos); level.updateNeighborsAt(pos, this);
        }
        super.onRemove(state, level, pos, next, moved);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
            BlockPos pos, Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        open(level, pos, player);
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        open(level, pos, player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    private void open(Level level, BlockPos pos, Player player) {
        if (level.isClientSide || !(player instanceof ServerPlayer serverPlayer)) return;
        serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, p) ->
                new LongDistanceTerminalMenu(id, inventory, pos), Component.translatable(
                        "container.orionstech.long_distance_" + kind.id + "_terminal")),
                buffer -> buffer.writeBlockPos(pos));
    }
}
