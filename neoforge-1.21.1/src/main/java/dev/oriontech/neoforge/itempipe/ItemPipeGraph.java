package dev.oriontech.neoforge.itempipe;

import java.util.*;

/** 토폴로지와 실제 파이프 길이만 캐싱한다. 경로별 용량/재질 계산은 하지 않는다. */
public final class ItemPipeGraph {
    private final Map<Long,List<Long>> edges;
    private final Map<Long,Map<Long,Integer>> distances=new HashMap<>();
    public ItemPipeGraph(Map<Long,List<Long>> edges){var copy=new HashMap<Long,List<Long>>();edges.forEach((p,e)->copy.put(p,List.copyOf(e)));this.edges=Map.copyOf(copy);}
    public Map<Long,Integer> distances(long source){return distances.computeIfAbsent(source,start->distances(start,Set.of()));}
    public Map<Long,Integer> distances(long source,Set<Long> closed){
        var result=new HashMap<Long,Integer>();
        var queue=new ArrayDeque<Long>();
        result.put(source,0);
        queue.add(source);
        while(!queue.isEmpty()){
            long pos=queue.remove();
            int distance=result.get(pos)+1;
            for(long next:edges.getOrDefault(pos,List.of())){
                if(result.containsKey(next)||closed.contains(next))continue;
                result.put(next,distance);
                queue.add(next);
            }
        }
        return Map.copyOf(result);
    }
    /** 목적지별 경로 캐시에 필요한 거리만 복사한 뒤 전체 블록 거리표는 해제한다. */
    public void releaseDistances(long source){distances.remove(source);}
    public Set<Long> positions(){return edges.keySet();}
}
