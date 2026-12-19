package dev.oriontech.neoforge.validation;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import dev.oriontech.neoforge.validation.ShadowValidation.State;

/** Immutable topology, mutable published results. Children may belong to different dimensions.
 * New parents can only refer to existing nodes, so constructing a cycle is impossible. */
public final class ValidationGroup implements AutoCloseable {
    private final List<ValidationGroup> parents=new ArrayList<>();
    private final List<ValidationGroup> children;
    private final EnumMap<State,Integer> counts=new EnumMap<>(State.class);
    private enum Mode { ALL, ANY, EQUAL }
    private final Mode mode;
    private ShadowValidation.Handle leaf;
    private List<ValidationNetwork.Input> networks;
    void watch(ValidationNetwork.Input input) {
        if(networks==null) networks=new ArrayList<>();
        networks.add(input);
    }
    void unwatch(ValidationNetwork.Input input) {
        if(networks!=null && networks.remove(input) && networks.isEmpty()) networks=null;
    }
    private State state;
    private boolean closed;

    private ValidationGroup(ShadowValidation.Handle leaf) {
        this.leaf=leaf; this.children=List.of(); this.mode=Mode.ALL;
        state=leaf.state();
        leaf.observe(this);
    }
    private ValidationGroup(List<ValidationGroup> children,Mode mode) {
        this.children=List.copyOf(children); this.mode=mode; this.leaf=null;
        if(children.isEmpty()) throw new IllegalArgumentException("Missing children");
        for(var child:this.children) {
            child.parents.add(this);
            counts.merge(child.state,1,Integer::sum);
        }
        state=evaluate();
    }
    public static ValidationGroup leaf(ShadowValidation.Handle handle) { return new ValidationGroup(handle); }
    public static ValidationGroup all(List<ValidationGroup> children) { return new ValidationGroup(children,Mode.ALL); }
    public static ValidationGroup any(List<ValidationGroup> children) { return new ValidationGroup(children,Mode.ANY); }
    public static ValidationGroup equal(List<ValidationGroup> orbit) { return new ValidationGroup(orbit,Mode.EQUAL); }
    public State state() { return state; }
    private State evaluate() {
        int valid=counts.getOrDefault(State.VALID,0),invalid=counts.getOrDefault(State.INVALID,0);
        if(mode==Mode.EQUAL) {
            if(valid>0 && invalid>0) return State.INVALID;
            if(valid==children.size() || invalid==children.size()) return State.VALID;
        } else {
            if(mode==Mode.ALL && invalid>0 || mode==Mode.ANY && invalid==children.size()) return State.INVALID;
            if(mode==Mode.ALL && valid==children.size() || mode==Mode.ANY && valid>0) return State.VALID;
        }
        return counts.getOrDefault(State.UNKNOWN,0)+counts.getOrDefault(State.REMOVED,0)>0 ? State.UNKNOWN : State.SCANNING;
    }

    private record Change(ValidationGroup node,State before,State after) {}
    void publish(State next) {
        if(state==next || closed) return;
        var queue=new ArrayDeque<Change>();
        queue.add(new Change(this,state,next));
        state=next;
        while(!queue.isEmpty()) {
            Change change=queue.remove();
            if(change.node.networks!=null)
                for(var input:change.node.networks) input.update(change.after);
            for(var parent:change.node.parents) {
                parent.counts.merge(change.before,-1,Integer::sum);
                parent.counts.merge(change.after,1,Integer::sum);
                State result=parent.evaluate();
                if(parent.state!=result) {
                    queue.add(new Change(parent,parent.state,result));
                    parent.state=result;
                }
            }
        }
        if(next==State.REMOVED && leaf!=null && leaf.state()==State.REMOVED) leaf=null;
    }
    @Override public void close() {
        if(closed) return;
        publish(State.REMOVED);
        closed=true;
        for(var child:children) child.parents.remove(this);
        if(leaf!=null) leaf.unobserve(this);
        leaf=null;
    }
}
