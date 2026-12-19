package dev.oriontech.neoforge.itempipe;
import dev.oriontech.neoforge.pipe.PipePort;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;

/** 모델·클릭·실제 그래프가 같은 면의 연결 상태를 사용한다. */
public final class ItemPipeConnections {
    public enum Action { CUT,RESTORED,EXTENDED,RETRACTED }
    public static boolean hasTarget(Level level,BlockPos pos,Direction d){
        var other=pos.relative(d);return level.hasChunkAt(other)&&(dev.oriontech.neoforge.wormhole.WormholeLinks.surface(level,other,d.getOpposite())||level.getBlockState(other).getBlock() instanceof ItemPipeBlock
            ||level.getCapability(Capabilities.ItemHandler.BLOCK,other,d.getOpposite())!=null);
    }
    public static boolean linked(BlockState from,BlockState to,Direction d){
        return from.getBlock() instanceof ItemPipeBlock&&to.getBlock() instanceof ItemPipeBlock
            &&ItemPipeBlock.port(from,d)!=PipePort.NONE&&ItemPipeBlock.port(to,d.getOpposite())!=PipePort.NONE;
    }
    public static PipePort visible(ServerLevel level,BlockPos pos,BlockState state,Direction d){
        var own=ItemPipeConnectionData.get(level).at(pos);
        if(own.cut(d))return PipePort.NONE;
        var next=pos.relative(d);
        if(level.hasChunkAt(next)){
            var neighbor=level.getBlockState(next).getBlock();
            if(neighbor instanceof ItemPipeBlock&&ItemPipeConnectionData.get(level).at(next).cut(d.getOpposite()))return PipePort.NONE;
        }
        var mode=own.mode(d,ItemPipeBlock.port(state,d));
        boolean legacyArm=!own.known(d)&&(ItemPipeBlock.port(state,d)==PipePort.INPUT||ItemPipeBlock.port(state,d)==PipePort.OUTPUT);
        return hasTarget(level,pos,d)||own.extended(d)||legacyArm?mode:PipePort.NONE;
    }
    public static BlockState refreshed(ServerLevel level,BlockPos pos,BlockState state){
        for(var d:Direction.values())state=state.setValue(ItemPipeBlock.PORTS[d.ordinal()],visible(level,pos,state,d));
        return state;
    }
    public static void apply(ServerLevel level,BlockPos pos){
        if(!level.hasChunkAt(pos)||!(level.getBlockState(pos).getBlock() instanceof ItemPipeBlock pipe))return;
        var old=level.getBlockState(pos);var next=refreshed(level,pos,old);
        if(old!=next){level.setBlock(pos,next,3);ItemPipeNetworks.changed(level,pos);}
        if(pipe.needsBlockEntity(next)){
            if(level.getBlockEntity(pos)==null)level.setBlockEntity(new ItemPipeBlockEntity(pos,next));
        }else if(level.getBlockEntity(pos) instanceof ItemPipeBlockEntity be&&!be.hasRecovery())level.removeBlockEntity(pos);
        if(level.getBlockEntity(pos) instanceof ItemPipeBlockEntity be)ItemPipeNetworks.refresh(level,be);
    }
    public static Action toggle(ServerLevel level,BlockPos pos,Direction d){
        var data=ItemPipeConnectionData.get(level);var state=level.getBlockState(pos);var own=data.at(pos).withMode(d,data.at(pos).mode(d,ItemPipeBlock.port(state,d)));
        if(hasTarget(level,pos,d)){
            boolean cut=ItemPipeBlock.port(state,d)!=PipePort.NONE;
            data.put(pos,own.cut(d,cut));var neighbor=pos.relative(d);
            if(level.hasChunkAt(neighbor)&&level.getBlockState(neighbor).getBlock() instanceof ItemPipeBlock){
                var opposite=d.getOpposite();var peer=data.at(neighbor);
                data.put(neighbor,peer.withMode(opposite,peer.mode(opposite,ItemPipeBlock.port(level.getBlockState(neighbor),opposite))).cut(opposite,cut));
                apply(level,neighbor);
            }
            apply(level,pos);return cut?Action.CUT:Action.RESTORED;
        }
        boolean extend=!own.extended(d);data.put(pos,own.cut(d,false).extended(d,extend));apply(level,pos);
        return extend?Action.EXTENDED:Action.RETRACTED;
    }
    public static PipePort cycleMode(ServerLevel level,BlockPos pos,Direction d){
        var data=ItemPipeConnectionData.get(level);var own=data.at(pos);var next=own.mode(d,ItemPipeBlock.port(level.getBlockState(pos),d)).next();
        own=own.withMode(d,next);if(!hasTarget(level,pos,d)&&!own.cut(d))own=own.extended(d,true);
        data.put(pos,own);apply(level,pos);ItemPipeNetworks.changed(level,pos);return next;
    }
    private ItemPipeConnections(){}
}

