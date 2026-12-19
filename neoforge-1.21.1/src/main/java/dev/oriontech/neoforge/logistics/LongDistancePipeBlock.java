package dev.oriontech.neoforge.logistics;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** 연결 관계만 형성하며 자원 Capability와 BlockEntity를 제공하지 않는 장거리 구간 블록. */
public final class LongDistancePipeBlock extends Block {
    private final LongDistanceKind kind;
    public LongDistancePipeBlock(Properties properties, LongDistanceKind kind) { super(properties); this.kind = kind; }
    public boolean carriesItems() { return kind.items(); }
    LongDistanceKind kind() { return kind; }
    @Override protected MapCodec<? extends Block> codec() { return simpleCodec(p -> new LongDistancePipeBlock(p, kind)); }
    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (oldState.is(this) || !(level instanceof ServerLevel server)) return;
        LongDistanceNetworkData data = LongDistanceNetworkData.get(server, kind);
        data.set(pos, false, true); data.topologyChanged(server, pos); level.updateNeighborsAt(pos, this);
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!state.is(next.getBlock()) && level instanceof ServerLevel server) {
            LongDistanceNetworkData data = LongDistanceNetworkData.get(server, kind);
            data.set(pos, false, false); data.topologyChanged(server, pos); level.updateNeighborsAt(pos, this);
        }
        super.onRemove(state, level, pos, next, moved);
    }
}
