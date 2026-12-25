package dev.oriontech.neoforge.redstone;

import dev.oriontech.neoforge.pipe.PipeConnectionData;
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
    private final PipeConnectionData connections;
    private final SignalCable fixed;
    private int wirePower;
    private final Long2IntOpenHashMap required=new Long2IntOpenHashMap();
    private final ArrayDeque<BlockPos> pending=new ArrayDeque<>();

    private FixedCableSignal(ServerLevel level,SignalCable fixed){
        this.level=level;
        this.connections=PipeConnectionData.forSignalCables(level);
        this.fixed=fixed;
    }

    static void refresh(ServerLevel level,BlockPos start,SignalCable fixed){
        var search=new FixedCableSignal(level,fixed);
        // All touching lossless cables share one level. A repeater anywhere on it boosts the line.
        var line=new ArrayList<BlockPos>();
        search.pending.add(start.immutable());
        search.required.put(start.asLong(),1);
        int direct=0;
        boolean boost=false;
        while(!search.pending.isEmpty()){
            var pos=search.pending.removeFirst();
            line.add(pos);
            boost|=((SignalCable)level.getBlockState(pos).getBlock()).mode==SignalCable.Mode.REPEATER;
            var ports=search.connections.at(pos);
            for(var side:SIDES){
                if(ports.cut(side))continue;
                var next=pos.relative(side);
                if(!level.hasChunkAt(next))continue;
                var state=level.getBlockState(next);
                if(state.getBlock() instanceof SignalCable cable){
                    if(search.connections.at(next).cut(side.getOpposite()))continue;
                    if(cable.mode!=SignalCable.Mode.NORMAL)search.visit(next,1);
                    else search.wirePower=Math.max(search.wirePower,state.getValue(POWER));
                }else if(state.is(Blocks.REDSTONE_WIRE)){
                    search.wirePower=Math.max(search.wirePower,state.getValue(POWER));
                }else if(direct<15){
                    direct=Math.max(direct,search.externalSignal(next,state,side,0));
                }
            }
        }
        int target=direct;
        if(boost){
            target=direct>0 || search.wirePower>0 && search.hasSource(start,1,true)?15:0;
        }else if(search.wirePower>direct){
            // Test only mixed networks. A direct control hatch needs just the line walk above.
            int upper=search.wirePower;
            while(target<upper){
                int candidate=(target+upper+1)/2;
                if(search.hasSource(start,candidate,false))target=candidate;
                else upper=candidate-1;
            }
        }
        // Commit before notifying receivers, including both sides of a newly joined line.
        int changed=0;
        for(var pos:line){
            var state=level.getBlockState(pos);
            if(state.getValue(POWER)!=target && level.setBlock(pos,state.setValue(POWER,target),Block.UPDATE_CLIENTS))
                line.set(changed++,pos);
        }
        for(int i=0;i<changed;i++){
            var pos=line.get(i);
            level.updateNeighborsAt(pos,level.getBlockState(pos).getBlock());
        }
    }

    private void visit(BlockPos pos,int need){
        if(need>15)return;
        int previous=required.get(pos.asLong());
        if(previous!=0 && previous<=need)return;
        required.put(pos.asLong(),need);
        pending.add(pos.immutable());
    }

    private boolean hasSource(BlockPos start,int threshold,boolean feedback){
        required.clear();
        pending.clear();
        visit(start,threshold);
        while(!pending.isEmpty()){
            var pos=pending.removeFirst();
            var state=level.getBlockState(pos);
            int need=required.get(pos.asLong());
            boolean dust=state.is(Blocks.REDSTONE_WIRE);
            if(dust)feedback=true;
            if(state.getBlock() instanceof SignalCable cable && cable.mode==SignalCable.Mode.REPEATER){
                feedback=true;
                need=1;
            }
            var ports=dust?PipeConnectionData.Settings.EMPTY:connections.at(pos);
            for(var side:SIDES){
                if(ports.cut(side))continue;
                var next=pos.relative(side);
                if(!level.hasChunkAt(next))continue;
                var other=level.getBlockState(next);
                if(other.getBlock() instanceof SignalCable && connections.at(next).cut(side.getOpposite()))continue;
                if(other.getBlock() instanceof SignalCable || other.is(Blocks.REDSTONE_WIRE)){
                    boolean loss=dust?other.is(Blocks.REDSTONE_WIRE):((SignalCable)state.getBlock()).mode==SignalCable.Mode.NORMAL;
                    int upstream=loss?need+1:need;
                    if(other.getBlock() instanceof SignalCable peer && peer.mode!=SignalCable.Mode.NORMAL
                            || other.getValue(POWER)>=upstream)visit(next,upstream);
                }else if(externalSignal(next,other,side,need)>=need){
                    // Boosting a weak wire may hide removal of its source from neighbor updates.
                    // Only wire-fed lines need a follow-up check, never each cable in the line.
                    if(feedback)level.scheduleTick(start,fixed,2);
                    return true;
                }
                if(dust && side.getAxis().isHorizontal()){
                    var step=other.isRedstoneConductor(level,next)?next.above():next.below();
                    if(!level.hasChunkAt(step))continue;
                    if(step.getY()>pos.getY() && level.getBlockState(pos.above()).isRedstoneConductor(level,pos.above()))continue;
                    var wire=level.getBlockState(step);
                    if(wire.is(Blocks.REDSTONE_WIRE) && wire.getValue(POWER)>need)visit(step,need+1);
                }
            }
        }
        return false;
    }

    private int externalSignal(BlockPos pos,BlockState state,Direction side,int need){
        int power=state.getSignal(level,pos,side);
        if(power==15 || !state.shouldCheckWeakPower(level,pos,side))return power;
        for(var d:SIDES){
            var source=pos.relative(d);
            if(!level.hasChunkAt(source))continue;
            var neighbor=level.getBlockState(source);
            int strength=neighbor.getDirectSignal(level,source,d);
            if(strength==0 || strength<need)continue;
            if(!neighbor.is(Blocks.REDSTONE_WIRE))power=Math.max(power,strength);
            else if(need>0)visit(source,need);
            else wirePower=Math.max(wirePower,strength);
        }
        return power;
    }
}
