package dev.oriontech.neoforge.pressure;

import dev.oriontech.neoforge.creative.CreativeRegulator;
import dev.oriontech.neoforge.pipe.NetworkPipe;
import dev.oriontech.neoforge.pipe.PipeConnectionData;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.state.BlockState;

public final class PressurePipe extends NetworkPipe {
    final int throughput;
    public PressurePipe(int throughput) {
        if (throughput<=0 || throughput==Integer.MAX_VALUE) throw new IllegalArgumentException("Invalid pipe throughput");
        this.throughput=throughput;
    }
    @Override protected PipeConnectionData connections(ServerLevel level) { return PipeConnectionData.forPressure(level); }
    @Override protected boolean terminal(BlockState state, Direction face) {
        if (state.is(CreativeRegulator.COMPRESSOR.get())) return state.getValue(CreativeRegulator.FACING) == face;
        return state.getBlock() instanceof PressureHatch && state.getValue(PressureHatch.FACING)==face;
    }
    @Override protected void changed(ServerLevel level, BlockPos pos) { PressureNetworks.changed(level,pos); }
    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.orionstech.pressure.flow", Pressure.format(throughput)).withStyle(ChatFormatting.GRAY));
    }
    @Override protected void neighborChanged(BlockState state, net.minecraft.world.level.Level level, BlockPos pos,
            net.minecraft.world.level.block.Block block, BlockPos from, boolean moving) {
        super.neighborChanged(state,level,pos,block,from,moving);
        if (level instanceof ServerLevel server && block instanceof PressureHatch) changed(server,pos);
    }
}
