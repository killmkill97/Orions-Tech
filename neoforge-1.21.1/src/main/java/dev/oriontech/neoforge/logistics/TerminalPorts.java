package dev.oriontech.neoforge.logistics;

import dev.oriontech.neoforge.itempipe.ItemPipeBlock;
import dev.oriontech.neoforge.itempipe.ItemPipeConnectionData;
import dev.oriontech.neoforge.pipe.PipeBlock;
import dev.oriontech.neoforge.pipe.PipeConnectionData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

/** 일반 입출력은 통합형에서도 한 면만 허용한다. 렌치로 분리한 면은 세지 않는다. */
final class TerminalPorts {
    private TerminalPorts() {}

    static boolean multipleLocal(ServerLevel level, BlockPos terminal, LongDistanceKind kind) {
        boolean found = false;
        for (Direction side : Direction.values()) {
            BlockPos pos = terminal.relative(side);
            if (!level.hasChunkAt(pos)) continue;
            var block = level.getBlockState(pos).getBlock();
            var face = side.getOpposite();
            boolean connected = kind.items() && block instanceof ItemPipeBlock && !ItemPipeConnectionData.get(level).at(pos).cut(face)
                    || kind.fluids() && block instanceof PipeBlock && !PipeConnectionData.get(level).at(pos).cut(face);
            if (!connected) continue;
            if (found) return true;
            found = true;
        }
        return false;
    }
}
