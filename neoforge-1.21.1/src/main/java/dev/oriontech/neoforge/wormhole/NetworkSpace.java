package dev.oriontech.neoforge.wormhole;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import java.util.*;

/** 기존 압축 그래프의 long 키를 유지하면서 차원 좌표 충돌을 방지한다. 서버 수명에 종속된다. */
public final class NetworkSpace {
    private record Chunk(ServerLevel level,int x,int z){}
    private final Map<WormholeLinks.Node,Long> ids=new HashMap<>();
    private final Map<Long,WormholeLinks.Node> nodes=new HashMap<>();
    private final Map<Chunk,Long> chunks=new HashMap<>();
    private long next=1;
    public long id(ServerLevel level,BlockPos pos){return id(new WormholeLinks.Node(level,pos));}
    public long id(WormholeLinks.Node node){return ids.computeIfAbsent(node,n->{long id=next++;nodes.put(id,n);return id;});}
    public long known(ServerLevel level,BlockPos pos){return ids.getOrDefault(new WormholeLinks.Node(level,pos),-1L);}
    public long knownChunk(ServerLevel level,int x,int z){return chunks.getOrDefault(new Chunk(level,x,z),-1L);}
    public WormholeLinks.Node node(long id){return Objects.requireNonNull(nodes.get(id));}
    public long chunk(ServerLevel level,int x,int z){return chunks.computeIfAbsent(new Chunk(level,x,z),n->next++);}
}
