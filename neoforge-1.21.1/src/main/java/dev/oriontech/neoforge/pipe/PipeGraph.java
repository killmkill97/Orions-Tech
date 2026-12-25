package dev.oriontech.neoforge.pipe;

import java.util.*;

/** 월드/API와 분리한 구간 압축 그래프. 토폴로지 변경 시에만 build한다. */
public final class PipeGraph {
    public record Node(long pos, String kind, int rate, int maxCelsius, boolean terminal, List<Long> neighbors) {}
    public static final class Segment {
        public final int id, rate, maxCelsius;
        public final List<Long> positions;
        public final Map<Integer, Long> entries = new LinkedHashMap<>();
        private long usageTick = Long.MIN_VALUE;
        private int used;
        private Segment(int id, Node node, List<Long> positions) {
            this.id = id; rate = node.rate; maxCelsius = node.maxCelsius;
            this.positions = List.copyOf(positions);
        }
        public int remaining(long tick) { return rate - (usageTick == tick ? used : 0); }
        public int used(long tick) { return usageTick == tick ? used : 0; }
        private void consume(long tick, int amount) {
            if (usageTick != tick) { usageTick = tick; used = 0; }
            used += amount;
        }
    }
    public record Route(List<Integer> segments) {}
    public record Filter(Object key, java.util.function.IntPredicate allows) {}
    private record RouteKey(int from, int to, int temperature, Object filterKey) {}
    public void clearRoutes() { routeCache.clear(); }
    public final List<Segment> segments = new ArrayList<>();
    public final Map<Long, Integer> membership = new HashMap<>();
    private final Map<RouteKey, Optional<Route>> routeCache = new LinkedHashMap<>(16, .75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<RouteKey, Optional<Route>> entry) {
            return size() > 4096;
        }
    };

    public static PipeGraph build(Map<Long, Node> nodes) {
        PipeGraph graph = new PipeGraph();
        // 구간 경계: 분기, 기계 접점, BE, 다른 재질/크기를 만나는 지점.
        Set<Long> boundaries = new HashSet<>();
        for (Node n : nodes.values()) {
            if (n.terminal || n.neighbors.size() > 2 || n.neighbors.stream()
                    .anyMatch(p -> !nodes.containsKey(p) || !nodes.get(p).kind.equals(n.kind))) boundaries.add(n.pos);
        }
        for (long p : boundaries) graph.add(nodes.get(p), List.of(p));
        for (Node node : nodes.values()) {
            if (graph.membership.containsKey(node.pos)) continue;
            List<Long> chain = new ArrayList<>();
            ArrayDeque<Long> queue = new ArrayDeque<>();
            Set<Long> seen = new HashSet<>();
            queue.add(node.pos); seen.add(node.pos);
            while (!queue.isEmpty()) {
                long p = queue.removeFirst(); chain.add(p);
                for (long next : nodes.get(p).neighbors) {
                    if (!boundaries.contains(next) && nodes.containsKey(next) && seen.add(next)) queue.add(next);
                }
            }
            graph.add(node, chain);
        }
        for (Node n : nodes.values()) {
            int own = graph.membership.get(n.pos);
            for (long p : n.neighbors) {
                Integer other = graph.membership.get(p);
                if (other != null && other != own) graph.segments.get(own).entries.put(other, n.pos);
            }
        }
        return graph;
    }

    private void add(Node n, List<Long> positions) {
        int id = segments.size(); segments.add(new Segment(id, n, positions));
        for (long p : positions) membership.put(p, id);
    }

    /** 내열 경로를 먼저 찾고 포화되면 캐시를 바꾸지 않고 잔여 용량 그래프에서 우회한다. */
    public Route route(int from, int to, int temperature, long tick) {
        return route(from,to,temperature,tick,0);
    }
    public Route route(int from,int to,int temperature,long tick,int boost) {
        return route(from,to,temperature,tick,boost,null);
    }
    private Optional<Route> cached(int from,int to,int temperature,long tick,Filter filter) {
        RouteKey key = new RouteKey(from,to,temperature,filter==null?null:filter.key());
        return routeCache.computeIfAbsent(key,
                ignored -> Optional.ofNullable(search(from,to,temperature,tick,false,0,filter)));
    }
    public Route route(int from,int to,int temperature,long tick,int boost,Filter filter) {
        Optional<Route> cached = cached(from,to,temperature,tick,filter);
        if (cached.isEmpty()) return null;
        Route route = cached.get();
        return remaining(route,tick,boost) > 0 ? route : search(from,to,temperature,tick,true,boost,filter);
    }

    public boolean hasThermalRoute(int from, int to, int temperature, long tick) {
        return hasThermalRoute(from,to,temperature,tick,null);
    }
    public boolean hasThermalRoute(int from,int to,int temperature,long tick,Filter filter) {
        return cached(from,to,temperature,tick,filter).isPresent();
    }

    private Route search(int from, int to, int temperature, long tick, boolean residual,int boost,Filter filter) {
        if(filter!=null && !filter.allows.test(from))return null;
        int[] previous = new int[segments.size()]; Arrays.fill(previous, -2);
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        if (segments.get(from).maxCelsius < temperature || residual && segments.get(from).remaining(tick)+boost <= 0) return null;
        previous[from] = -1; queue.add(from);
        while (!queue.isEmpty()) {
            int id = queue.removeFirst();
            if (id == to) {
                List<Integer> path = new ArrayList<>();
                for (int cursor = to; cursor >= 0; cursor = previous[cursor]) path.add(cursor);
                Collections.reverse(path); return new Route(List.copyOf(path));
            }
            for (int next : segments.get(id).entries.keySet()) {
                Segment segment = segments.get(next);
                if (previous[next] != -2 || segment.maxCelsius < temperature
                        || residual && segment.remaining(tick) <= 0 || filter!=null && !filter.allows.test(next)) continue;
                previous[next] = id; queue.add(next);
            }
        }
        return null;
    }

    public int remaining(Route path, long tick) {
        return remaining(path,tick,0);
    }

    /** 가압은 해당 경로의 시작 구간에서만 유효하다. 통과하는 다른 배관에는 적용하지 않는다. */
    public int remaining(Route path, long tick, int boost) {
        int result = Integer.MAX_VALUE;
        for (int id : path.segments) {
            result = Math.min(result,segments.get(id).remaining(tick)+boost);
            boost=0;
        }
        return result;
    }

    public void consume(Route path, long tick, int amount) {
        consume(path,tick,amount,0);
    }
    public void consume(Route path,long tick,int amount,int boost) {
        if (amount < 0 || amount > remaining(path,tick,boost)) throw new IllegalArgumentException("Pipe throughput exceeded");
        for (int id : path.segments) segments.get(id).consume(tick, amount);
    }

    /** 구조 변경이 같은 틱 안에 일어나도 이미 쓴 공유 구간 대역폭을 다시 쓸 수 없다. */
    public void restoreUsage(Map<Long, Integer> usage, long tick) {
        for (Segment segment : segments) {
            int used = 0;
            for (long pos : segment.positions) used = Math.max(used, usage.getOrDefault(pos, 0));
            if (used > 0) segment.consume(tick, used);
        }
    }

    public long firstOverheated(Route path, int temperature, long sourcePos) {
        for (int i = 0; i < path.segments.size(); i++) {
            Segment segment = segments.get(path.segments.get(i));
            if (temperature <= segment.maxCelsius) continue;
            return i == 0 ? sourcePos : segment.entries.get(path.segments.get(i - 1));
        }
        throw new IllegalArgumentException("No overheated pipe on route");
    }
}
