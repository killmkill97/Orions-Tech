package dev.oriontech.neoforge.wormhole;

import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 네트워크 어댑터용 가상 인접 간선. 저장 능력이나 송수신 버퍼를 제공하지 않는다. */
public final class WormholeLinks {
    public record Node(ServerLevel level,BlockPos pos) {public Node{pos=pos.immutable();}}
    public record Link(Node target,Direction face) {}
    public static boolean surface(Level level,BlockPos pos,Direction outward){
        if(!level.hasChunkAt(pos))return false;var state=level.getBlockState(pos);
        if(!(state.getBlock() instanceof WormholeBlock))return false;
        // 내부 칸이나 모서리의 다른 면은 해당 접점으로 해석하지 않는다.
        var delta=pos.subtract(WormholeBlock.center(state,pos));
        return delta.getX()*outward.getStepX()+delta.getY()*outward.getStepY()+delta.getZ()*outward.getStepZ()==state.getValue(WormholeBlock.RADIUS);
    }
    public static Link remote(ServerLevel level,BlockPos pipe,Direction toward){
        var cell=pipe.relative(toward);if(!surface(level,cell,toward.getOpposite()))return null;
        var state=level.getBlockState(cell);var data=WormholeData.get(level);
        var end=data.at(new WormholeData.Address(level.dimension().location(),WormholeBlock.center(state,cell)));
        if(end==null)return null;var peer=data.peer(end);if(peer==null)return null;
        var target=level.getServer().getLevel(ResourceKey.create(Registries.DIMENSION,peer.address().dimension()));
        if(target==null||!loaded(level,end)||!loaded(target,peer))return null;
        var port=end.frame().port(cell,toward.getOpposite());if(port==null)return null;
        var destination=peer.frame().outside(port);
        return target.hasChunkAt(destination)?new Link(new Node(target,destination),peer.frame().normal(port.face()).getOpposite()):null;
    }
    public static boolean loaded(ServerLevel level,WormholeData.End end){
        var center=end.address().center();return level.hasChunkAt(center)&&level.getBlockEntity(center) instanceof WormholeBlockEntity be&&!be.isRemoved()&&end.equals(be.end());
    }
    private WormholeLinks(){}
}
