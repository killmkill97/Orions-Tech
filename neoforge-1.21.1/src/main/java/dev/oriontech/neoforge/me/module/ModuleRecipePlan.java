package dev.oriontech.neoforge.me.module;

import dev.oriontech.neoforge.machine.ProcessingRecipe;
import dev.oriontech.neoforge.machine.SingleMachineBlockEntity;
import dev.oriontech.neoforge.me.MeBuffer.Stack;
import dev.oriontech.neoforge.me.MeKey;
import dev.oriontech.neoforge.me.MePatternSpec;
import java.util.*;
import java.util.function.Predicate;

/** Allocate one CPU delivery. Ordinary slots may satisfy retained ingredients only. */
public record ModuleRecipePlan(List<Stack> retained, List<Stack> installed) {
    public static Map<MeKey,Long> amounts(List<Stack> stacks) {
        var amounts = new LinkedHashMap<MeKey,Long>();
        for (var stack : stacks) amounts.merge(stack.key(), stack.amount(), Math::addExact);
        return amounts;
    }

    public static List<Stack> guaranteed(ProcessingRecipe recipe) {
        var result = new ArrayList<Stack>();
        for (var item : recipe.itemsOut()) result.add(new Stack(MeKey.of(item), item.getCount()));
        for (var fluid : recipe.fluidsOut()) result.add(new Stack(MeKey.of(fluid), fluid.getAmount()));
        return result;
    }

    public static boolean outputsMatch(ProcessingRecipe recipe, MePatternSpec spec) {
        return !spec.outputs().isEmpty() && amounts(guaranteed(recipe)).entrySet().containsAll(amounts(spec.outputs()).entrySet());
    }

    private record Need(long count, boolean consumed, Predicate<MeKey> accepts) {}

    /** A null machine supplies hypothetical catalysts for recipe discovery only. */
    public static ModuleRecipePlan allocate(ProcessingRecipe recipe, List<Stack> delivery, SingleMachineBlockEntity machine) {
        var needs = new ArrayList<Need>();
        for (var item : recipe.itemsIn()) needs.add(new Need(item.count(), item.consumed(), k -> !k.isFluid() && recipe.matchesItem(item, k.item())));
        for (var fluid : recipe.fluidIngredients()) needs.add(new Need(fluid.amount(), fluid.consumed(), k -> k.isFluid() && fluid.matches(k.fluid())));
        var supplied = new ArrayList<>(delivery);
        int cpu = supplied.size();
        if (machine != null) {
            int mold = machine.kind().moldSlot();
            for (int i=0; i<machine.kind().itemInputs(); i++) {
                var stack = machine.getItem(i);
                if (!stack.isEmpty() && (mold < 0 || i == mold)) supplied.add(new Stack(MeKey.of(stack),stack.getCount()));
            }
            for (int i=0; i<machine.kind().fluidInputs(); i++) {
                var stack = machine.fluids().getFluidInTank(i);
                if (!stack.isEmpty()) supplied.add(new Stack(MeKey.of(stack),stack.getAmount()));
            }
        }

        int firstNeed = 1 + supplied.size(), sink = firstNeed + needs.size();
        var flow = new Flow(sink+1);
        long total = 0, offered = 0;
        for (int j=0; j<needs.size(); j++) {
            var need = needs.get(j);
            flow.capacity[firstNeed+j][sink] = need.count();
            total += need.count();
            for (int i=0; i<supplied.size(); i++) {
                if ((i<cpu || !need.consumed()) && need.accepts().test(supplied.get(i).key()))
                    flow.capacity[1+i][firstNeed+j] = need.count();
            }
        }
        for (int i=0; i<cpu; i++) {
            if (supplied.get(i).amount() > total-offered) return null;
            offered += flow.capacity[0][1+i] = supplied.get(i).amount();
        }
        if (flow.send(sink) != offered) return null;
        for (int i=cpu; i<supplied.size(); i++) flow.capacity[0][1+i] = supplied.get(i).amount();
        if (machine == null) for (int j=0; j<needs.size(); j++) {
            if (!needs.get(j).consumed()) flow.capacity[0][firstNeed+j] = needs.get(j).count();
        }
        if (flow.send(sink) != total-offered) return null;
        var retained = new ArrayList<Stack>();
        var installed = new ArrayList<Stack>();
        for (int i=0; i<supplied.size(); i++) {
            long used = 0;
            for (int j=0; j<needs.size(); j++) if (!needs.get(j).consumed()) used += flow.capacity[firstNeed+j][1+i];
            if (used>0) (i<cpu ? retained : installed).add(new Stack(supplied.get(i).key(),used));
        }
        var reservations=amounts(installed).entrySet().stream().map(e->new Stack(e.getKey(),e.getValue())).toList();
        return new ModuleRecipePlan(List.copyOf(retained),reservations);
    }

    /** Residual paths reassign previously matched tags when a narrower ingredient needs the same key. */
    private static final class Flow {
        final long[][] capacity;
        Flow(int size) { capacity = new long[size][size]; }
        long send(int sink) {
            long sent = 0;
            int[] parent = new int[sink+1], queue = new int[sink+1];
            while (true) {
                Arrays.fill(parent,-1);
                parent[0] = 0;
                int head=0, tail=1;
                queue[0]=0;
                while (head<tail && parent[sink]<0) {
                    int from=queue[head++];
                    for (int to=1; to<=sink; to++) if (parent[to]<0 && capacity[from][to]>0) {
                        parent[to]=from;
                        queue[tail++]=to;
                    }
                }
                if (parent[sink]<0) return sent;
                long amount=Long.MAX_VALUE;
                for (int i=sink; i!=0; i=parent[i]) amount=Math.min(amount,capacity[parent[i]][i]);
                for (int i=sink; i!=0; i=parent[i]) {
                    capacity[parent[i]][i]-=amount;
                    capacity[i][parent[i]]+=amount;
                }
                sent+=amount;
            }
        }
    }
}
