package dev.oriontech.neoforge.pipe;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;

/** 모델·클릭·실제 그래프가 같은 면의 연결 상태를 사용한다. */
public final class PipeConnections {
    public enum Action { CUT,RESTORED,EXTENDED,RETRACTED }
    public static boolean hasTarget(Level level,BlockPos pos,Direction d){
        var other=pos.relative(d);return level.hasChunkAt(other)&&(dev.oriontech.neoforge.wormhole.WormholeLinks.surface(level,other,d.getOpposite())||level.getBlockState(other).getBlock() instanceof PipeBlock
            ||level.getCapability(Capabilities.FluidHandler.BLOCK,other,d.getOpposite())!=null);
    }
    public static boolean linked(BlockState from,BlockState to,Direction d){
        return from.getBlock() instanceof PipeBlock&&to.getBlock() instanceof PipeBlock
            &&PipeBlock.port(from,d)!=PipePort.NONE&&PipeBlock.port(to,d.getOpposite())!=PipePort.NONE;
    }
    public static PipePort visible(ServerLevel level,BlockPos pos,BlockState state,Direction d){
        var own=PipeConnectionData.get(level).at(pos);
        if(own.cut(d))return PipePort.NONE;
        var next=pos.relative(d);
        if(level.hasChunkAt(next)){
            var neighbor=level.getBlockState(next).getBlock();
            if(neighbor instanceof PipeBlock&&PipeConnectionData.get(level).at(next).cut(d.getOpposite()))return PipePort.NONE;
        }
        var mode=own.mode(d,PipeBlock.port(state,d));
        boolean legacyArm=!own.known(d)&&(PipeBlock.port(state,d)==PipePort.INPUT||PipeBlock.port(state,d)==PipePort.OUTPUT);
        return hasTarget(level,pos,d)||own.extended(d)||legacyArm?mode:PipePort.NONE;
    }
    public static BlockState refreshed(ServerLevel level,BlockPos pos,BlockState state){
        for(var d:Direction.values())state=state.setValue(PipeBlock.PORTS[d.ordinal()],visible(level,pos,state,d));
        boolean residual=state.getValue(PipeBlock.BUFFERED)
                || level.getBlockEntity(pos) instanceof PipeBlockEntity be && (be.hasPumps()||!be.fluid().isEmpty());
        return state.setValue(PipeBlock.BUFFERED,residual&&!PipeBlock.extracting(state));
    }
    public static void apply(ServerLevel level,BlockPos pos){
        if(!level.hasChunkAt(pos)||!(level.getBlockState(pos).getBlock() instanceof PipeBlock pipe))return;
        var old=level.getBlockState(pos);var next=refreshed(level,pos,old);
        if(old!=next)level.setBlock(pos,next,3);
        if(!pipe.needsBlockEntity(next)){if(level.getBlockEntity(pos) instanceof PipeBlockEntity)level.removeBlockEntity(pos);}
        else if(level.getBlockEntity(pos)==null)level.setBlockEntity(new PipeBlockEntity(pos,next));
        PipeNetworks.changed(level,pos);
    }
    public static Action toggle(ServerLevel level,BlockPos pos,Direction d){
        var data=PipeConnectionData.get(level);var state=level.getBlockState(pos);var own=data.at(pos).withMode(d,data.at(pos).mode(d,PipeBlock.port(state,d)));
        if(hasTarget(level,pos,d)){
            boolean cut=PipeBlock.port(state,d)!=PipePort.NONE;
            data.put(pos,own.cut(d,cut));var neighbor=pos.relative(d);
            if(level.hasChunkAt(neighbor)&&level.getBlockState(neighbor).getBlock() instanceof PipeBlock){
                var opposite=d.getOpposite();var peer=data.at(neighbor);
                data.put(neighbor,peer.withMode(opposite,peer.mode(opposite,PipeBlock.port(level.getBlockState(neighbor),opposite))).cut(opposite,cut));
                apply(level,neighbor);
            }
            apply(level,pos);return cut?Action.CUT:Action.RESTORED;
        }
        boolean extend=!own.extended(d);data.put(pos,own.cut(d,false).extended(d,extend));apply(level,pos);
        return extend?Action.EXTENDED:Action.RETRACTED;
    }
    public static PipePort cycleMode(ServerLevel level,BlockPos pos,Direction d){
        var data=PipeConnectionData.get(level);var own=data.at(pos);var next=own.mode(d,PipeBlock.port(level.getBlockState(pos),d)).next();
        own=own.withMode(d,next);if(!hasTarget(level,pos,d)&&!own.cut(d))own=own.extended(d,true);
        data.put(pos,own);apply(level,pos);return next;
    }
    private PipeConnections(){}
}

