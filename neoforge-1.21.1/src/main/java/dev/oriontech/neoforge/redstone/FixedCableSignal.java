package dev.oriontech.neoforge.redstone;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.POWER;

/** Trace back to a real source. A powered wire may just be carrying our own output. */
final class FixedCableSignal {
    private static final Direction[] SIDES=Direction.values();
    private final ServerLevel level;
    private final SignalCable fixed;
    private final Long2IntOpenHashMap required=new Long2IntOpenHashMap();
    private final ArrayDeque<BlockPos> pending=new ArrayDeque<>();

    private FixedCableSignal(ServerLevel level,SignalCable fixed){
        this.level=level;
        this.fixed=fixed;
    }

    static void refresh(ServerLevel level,BlockPos start,SignalCable fixed){
        var search=new FixedCableSignal(level,fixed);
        search.visit(start,1);
        int target=search.hasSource(start)?15:0;
        if(level.getBlockState(start).getValue(POWER)==target)return;

        // Commit the whole connected line before notifying receivers. No recursive propagation.
        var changed=new ArrayList<BlockPos>();
        search.pending.clear();
        search.pending.add(start.immutable());
        while(!search.pending.isEmpty()){
            var pos=search.pending.removeFirst();
            var state=level.getBlockState(pos);
            if(!state.is(fixed) || state.getValue(POWER)==target)continue;
            if(!level.setBlock(pos,state.setValue(POWER,target),Block.UPDATE_CLIENTS))continue;
            changed.add(pos);
            for(var side:SIDES){
                var next=pos.relative(side);
                if(level.hasChunkAt(next) && level.getBlockState(next).is(fixed))search.pending.add(next);
            }
        }
        for(var pos:changed)level.updateNeighborsAt(pos,fixed);
    }

    private void visit(BlockPos pos,int need){
        if(need>15)return;
        int previous=required.get(pos.asLong());
        if(previous!=0 && previous<=need)return;
        required.put(pos.asLong(),need);
        pending.add(pos.immutable());
    }

    private boolean hasSource(BlockPos start){
        while(!pending.isEmpty()){
            var pos=pending.removeFirst();
            var state=level.getBlockState(pos);
            int need=required.get(pos.asLong());
            boolean dust=state.is(Blocks.REDSTONE_WIRE);
            for(var side:SIDES){
                var next=pos.relative(side);
                if(!level.hasChunkAt(next))continue;
                var other=level.getBlockState(next);
                if(other.getBlock() instanceof SignalCable || other.is(Blocks.REDSTONE_WIRE)){
                    // Fixed cable accepts even 1. Ordinary cable and dust-to-dust links lose one.
                    int upstream=state.is(fixed)?1:dust && !other.is(Blocks.REDSTONE_WIRE)?need:need+1;
                    if(other.is(fixed) || other.getValue(POWER)>=upstream)visit(next,upstream);
                }else if(externalSignal(next,other,side,need)){
                    // Boosting a weak wire may hide removal of its source from neighbor updates.
                    // Only wire-fed lines need a follow-up check, never each cable in the line.
                    if(!state.is(fixed))level.scheduleTick(start,fixed,2);
                    return true;
                }
                if(dust && side.getAxis().isHorizontal()){
                    var step=other.isRedstoneConductor(level,next)?next.above():next.below();
                    if(step.getY()>pos.getY() && level.getBlockState(pos.above()).isRedstoneConductor(level,pos.above()))continue;
                    var wire=level.getBlockState(step);
                    if(wire.is(Blocks.REDSTONE_WIRE) && wire.getValue(POWER)>need)visit(step,need+1);
                }
            }
        }
        return false;
    }

    private boolean externalSignal(BlockPos pos,BlockState state,Direction side,int need){
        if(state.getSignal(level,pos,side)>=need)return true;
        if(!state.shouldCheckWeakPower(level,pos,side))return false;
        for(var d:SIDES){
            var source=pos.relative(d);
            if(!level.hasChunkAt(source))continue;
            var neighbor=level.getBlockState(source);
            if(neighbor.getDirectSignal(level,source,d)<need)continue;
            if(!neighbor.is(Blocks.REDSTONE_WIRE))return true;
            visit(source,need);
        }
        return false;
    }
}
