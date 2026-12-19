package dev.oriontech.neoforge.validation;

import dev.oriontech.neoforge.validation.ShadowValidation.State;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import net.minecraft.server.MinecraftServer;

/** All enabled modules must form one non-empty connected component. Vertices are module results.
 * An edit schedules a bounded BFS of this network; a removed bridge can affect every vertex. */
public final class ValidationNetwork implements ShadowValidation.Job,AutoCloseable {
    public static final class Topology {
        private final int[][] edges;
        public Topology(int vertices,int[][] pairs) {
            if(vertices<1) throw new IllegalArgumentException("Empty network");
            int[] degree=new int[vertices];
            for(int[] edge:pairs) {
                if(edge.length!=2 || edge[0]<0 || edge[0]>=vertices || edge[1]<0 || edge[1]>=vertices)
                    throw new IllegalArgumentException("Edge outside topology");
                degree[edge[0]]++; degree[edge[1]]++;
            }
            edges=new int[vertices][];
            for(int i=0;i<vertices;i++) edges[i]=new int[degree[i]];
            for(int[] edge:pairs) {
                edges[edge[0]][--degree[edge[0]]]=edge[1];
                edges[edge[1]][--degree[edge[1]]]=edge[0];
            }
        }
    }
    final class Input {
        final int id;
        final ValidationGroup source;
        State last;
        Input(int id,ValidationGroup source) { this.id=id; this.source=source; }
        void update(State next) {
            if(next==last || closed) return;
            if(last!=null && uncertain(last)) missing--;
            if(uncertain(next)) missing++;
            enabled.set(id,next==State.VALID);
            if(last==State.VALID) enabledCount--;
            if(next==State.VALID) enabledCount++;
            last=next;
            restart=true;
            state=missing>0 ? State.UNKNOWN : State.SCANNING;
            if(missing==0) ShadowValidation.submit(server,ValidationNetwork.this);
        }
    }

    private final MinecraftServer server;
    private final Topology topology;
    private final List<Input> inputs=new ArrayList<>();
    private final BitSet enabled=new BitSet();
    private final int[] queue;
    private final long[] visited;
    private int missing,enabledCount,head,tail,edgeCursor;
    private long epoch;
    private boolean restart,closed;
    private State state=State.SCANNING;
    public ValidationNetwork(MinecraftServer server,Topology topology,List<ValidationGroup> nodes) {
        if(!server.isSameThread() || topology.edges.length!=nodes.size()) throw new IllegalArgumentException("Network inputs");
        this.server=server; this.topology=topology;
        queue=new int[nodes.size()]; visited=new long[nodes.size()];
        for(int i=0;i<nodes.size();i++) {
            Input input=new Input(i,nodes.get(i));
            inputs.add(input);
            input.source.watch(input);
            input.update(input.source.state());
        }
    }
    private static boolean uncertain(State value) { return value!=State.VALID && value!=State.INVALID; }
    public State state() { return state; }
    @Override public boolean runSlice() {
        if(closed || missing!=0) return false;
        if(restart) {
            restart=false;
            if(++epoch==0) { Arrays.fill(visited,0); epoch=1; }
            head=0; tail=0; edgeCursor=0;
            int start=enabled.nextSetBit(0);
            if(start>=0) { visited[start]=epoch; queue[tail++]=start; }
        }
        for(int budget=0;head<tail && budget<64;budget++) {
            int[] edges=topology.edges[queue[head]];
            if(edgeCursor==edges.length) { head++; edgeCursor=0; continue; }
            int neighbor=edges[edgeCursor++];
            if(enabled.get(neighbor) && visited[neighbor]!=epoch) {
                visited[neighbor]=epoch;
                queue[tail++]=neighbor;
            }
        }
        if(head<tail) return true;
        state=tail>0 && tail==enabledCount ? State.VALID : State.INVALID;
        return false;
    }
    @Override public void close() {
        if(closed) return;
        closed=true; state=State.REMOVED;
        ShadowValidation.cancel(server,this);
        for(var input:inputs) input.source.unwatch(input);
        inputs.clear();
    }
}
