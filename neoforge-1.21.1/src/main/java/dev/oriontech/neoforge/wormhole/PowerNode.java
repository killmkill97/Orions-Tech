package dev.oriontech.neoforge.wormhole;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** GE 경로 연산에 사용하는 차원 포함 주소. 가상 간선은 실제 전선 노드로 바로 이어진다. */
public record PowerNode(ServerLevel level,BlockPos pos) {
    public PowerNode{pos=pos.immutable();}
    private WormholeLinks.Link link(Direction direction){
        if(!(state().getBlock() instanceof dev.gridengineering.block.WireBlock))return null;
        var link=WormholeLinks.remote(level,pos,direction);
        return link!=null&&link.target().level().getBlockState(link.target().pos()).getBlock() instanceof dev.gridengineering.block.WireBlock?link:null;
    }
    public PowerNode relative(Direction direction){var link=link(direction);return link==null?new PowerNode(level,pos.relative(direction)):new PowerNode(link.target().level(),link.target().pos());}
    public Direction opposite(Direction direction){var link=link(direction);return link==null?direction.getOpposite():link.face();}
    public boolean loaded(){return level.hasChunkAt(pos);}
    public BlockState state(){return loaded()?level.getBlockState(pos):net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();}
    public BlockEntity blockEntity(){return loaded()?level.getBlockEntity(pos):null;}
    public PowerNode immutable(){return this;}
    public long asLong(){return WormholePower.space(level).id(level,pos);}
    public static PowerNode of(ServerLevel level,long id){var n=WormholePower.space(level).node(id);return new PowerNode(n.level(),n.pos());}
}
