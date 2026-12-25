package dev.oriontech.neoforge.heat;

import dev.oriontech.neoforge.creative.CreativeRegulator;
import dev.kmutliblock.block.FluidHatchBlock;
import dev.oriontech.neoforge.me.MeHatches;
import dev.oriontech.neoforge.pipe.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;

public final class HeatPipe extends NetworkPipe {
    @Override protected PipeConnectionData connections(ServerLevel level) { return PipeConnectionData.forHeat(level); }
    @Override protected boolean terminal(BlockState state, Direction face) {
        if (state.is(CreativeRegulator.THERMOSTAT.get())) return state.getValue(CreativeRegulator.FACING) == face;
        if (state.getBlock() instanceof CoolingFan) return state.getValue(BlockStateProperties.HORIZONTAL_FACING) != face;
        boolean port = state.getBlock() instanceof HeatHatch || state.getBlock() instanceof FluidHatchBlock
                || state.getBlock() instanceof MeHatches.MeBlock me && me.kind.fluid();
        return port && state.getValue(BlockStateProperties.FACING) == face;
    }
    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (level instanceof ServerLevel server && !old.is(this)) HeatNetworks.get(server).add(pos);
        super.onPlace(state,level,pos,old,moving);
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (level instanceof ServerLevel server && !next.is(this)) HeatNetworks.get(server).remove(pos);
        super.onRemove(state,level,pos,next,moving);
    }
    @Override protected void changed(ServerLevel level, BlockPos pos) { HeatNetworks.changed(level, pos); }
    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(state,level,pos,block,from,moving);
        if (level instanceof ServerLevel server && !(block instanceof HeatPipe))
            HeatNetworks.terminalChanged(server,pos,from);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) HeatNetworks.inspect(server,pos,player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
