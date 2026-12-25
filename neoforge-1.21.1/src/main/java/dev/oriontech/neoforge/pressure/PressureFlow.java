package dev.oriontech.neoforge.pressure;

import java.util.Arrays;

/** Junctions spend the same per-tick budget on every path through them. Only terminals store pressure. */
final class PressureFlow {
    private final int[][] edges;
    private final int[] capacity, remaining, previous, queue;
    private final int[] ports, fixed;
    private final long[] transferred;
    private int regulatorCursor;

    long transferred(int index) { return transferred[index]; }
    private int cursor;
    private final int directLimit;

    PressureFlow(int[][] edges, int[] capacity, int[] ports) {
        this(edges, capacity, ports, new int[0]);
    }

    PressureFlow(int[][] edges, int[] capacity, int[] ports, int[] fixed) {
        this.fixed=fixed;
        this.transferred=new long[fixed.length];
        this.edges=edges;
        this.capacity=capacity;
        this.ports=ports;
        remaining=new int[edges.length];
        previous=new int[edges.length];
        queue=new int[edges.length];
        // A two-port tree has exactly one route, even with unused branches.
        int limit=0;
        if (ports.length>0 && ports.length+fixed.length==2 && Arrays.stream(edges).mapToInt(e->e.length).sum()==2*(edges.length-1)) {
            int[] probe=new int[edges.length];
            int from = fixed.length==0 ? ports[1] : fixed[0];
            probe[from]=2;
            System.arraycopy(capacity,0,remaining,0,capacity.length);
            if (findSink(from,probe,1)==ports[0]) {
                limit=Integer.MAX_VALUE;
                for (int i=ports[0];i!=from;i=previous[i]) limit=Math.min(limit,capacity[i]);
            }
        }
        directLimit=limit;
    }

    // A residual search can bypass a saturated segment. Do not move the last indivisible unit back and forth.
    boolean balance(int[] pressure) {
        if (directLimit>0 && fixed.length==1) {
            int port=ports[0];
            int flow=Math.clamp(pressure[fixed[0]]-pressure[port],-directLimit,directLimit);
            pressure[port]+=flow;
            transferred[0]=flow;
            return flow!=0;
        }
        if (directLimit>0) {
            int a=ports[0], b=ports[1];
            int flow=Math.clamp((pressure[a]-pressure[b])/2,-directLimit,directLimit);
            pressure[a]-=flow;
            pressure[b]+=flow;
            return flow!=0;
        }
        boolean regulated = fixed.length>0 && regulate(pressure);
        if (ports.length<2) return regulated;
        long total=0;
        int min=Integer.MAX_VALUE, max=0;
        for (int port:ports) {
            total+=pressure[port];
            min=Math.min(min,pressure[port]);
            max=Math.max(max,pressure[port]);
        }
        if (max-min<=1) return regulated;
        int floor=(int)(total/ports.length), ceil=(int)((total+ports.length-1)/ports.length);
        if (fixed.length==0) System.arraycopy(capacity,0,remaining,0,capacity.length);
        cursor=(cursor+1)%ports.length;
        while (true) {
            int from=-1;
            for (int i=0;i<ports.length;i++) {
                int port=ports[(i+cursor)%ports.length];
                if (remaining[port]>0 && pressure[port]>floor && (from<0 || pressure[port]>pressure[from])) from=port;
            }
            if (from<0) break;
            int to=findSink(from,pressure,ceil);
            if (to<0) {
                remaining[from]=0;
                continue;
            }
            int units=Math.min((pressure[from]-pressure[to])/2, Math.min(pressure[from]-floor,ceil-pressure[to]));
            for (int i=to;i!=from;i=previous[i]) units=Math.min(units,remaining[i]);
            for (int i=to;i!=from;i=previous[i]) remaining[i]-=units;
            pressure[from]-=units;
            pressure[to]+=units;
        }
        return true;
    }

    // Fixed contacts keep their own pressure. Spend only the residual capacity of real pipes.
    private boolean regulate(int[] pressure) {
        System.arraycopy(capacity,0,remaining,0,capacity.length);
        Arrays.fill(transferred,0);
        boolean moved=false;
        regulatorCursor=(regulatorCursor+1)%fixed.length;
        for (int i=0;i<fixed.length;i++) {
            int index=(regulatorCursor+i)%fixed.length;
            int from=fixed[index];
            while (true) {
                int to=findSink(from,pressure,0);
                if (to<0) break;
                int gap=pressure[from]-pressure[to];
                int units=Math.abs(gap);
                for (int j=to;j!=from;j=previous[j]) units=Math.min(units,remaining[j]);
                for (int j=to;j!=from;j=previous[j]) remaining[j]-=units;
                int flow=gap>0?units:-units;
                pressure[to]+=flow;
                transferred[index]+=flow;
                moved=true;
            }
        }
        return moved;
    }

    private int findSink(int from,int[] pressure,int ceil) {
        Arrays.fill(previous,-1);
        int end=1, target=-1;
        previous[from]=from;
        queue[0]=from;
        for (int i=0;i<end;i++) {
            int node=queue[i];
            for (int next:edges[node]) {
                if (remaining[next]==0 || previous[next]!=-1) continue;
                previous[next]=node;
                if (capacity[next]==Integer.MAX_VALUE) {
                    if (capacity[from]==0) {
                        int gap=Math.abs(pressure[from]-pressure[next]);
                        if (gap>0 && (target<0 || gap>Math.abs(pressure[from]-pressure[target]))) target=next;
                    } else if (pressure[next]<ceil && pressure[from]-pressure[next]>=2
                            && (target<0 || pressure[next]<pressure[target])) target=next;
                } else queue[end++]=next;
            }
        }
        return target;
    }
}
