package dev.oriontech.neoforge.machine;

import java.util.Arrays;
import java.util.List;

/** Allocation for overlapping fluid tags. Reverse edges let a later exact input reclaim its only compatible tank. */
public final class FluidInputPlan {
    static int[] tagged(List<ProcessingRecipe.FluidInput> inputs, MachineFluidStorage tanks, int count) {
        return tagged(inputs, java.util.stream.IntStream.range(0, count).mapToObj(t -> tanks.tank(t).getFluid()).toList());
    }

    public static int[] tagged(List<ProcessingRecipe.FluidInput> inputs, List<net.neoforged.neoforge.fluids.FluidStack> fluids) {
        return tagged(inputs, fluids, 1);
    }

    public static int[] tagged(List<ProcessingRecipe.FluidInput> inputs, List<net.neoforged.neoforge.fluids.FluidStack> fluids, int copies) {
        int count = fluids.size();
        int firstTank=1+inputs.size(), sink=firstTank+count;
        int[][] remaining=new int[sink+1][sink+1];
        for(int i=0;i<inputs.size();i++) {
            var input=inputs.get(i);
            int amount = input.consumed() ? Math.multiplyExact(input.amount(), copies) : input.amount();
            remaining[0][i+1]=amount;
            for(int t=0;t<count;t++) {
                var fluid=fluids.get(t);
                if(!fluid.isEmpty() && input.matches(fluid)) remaining[i+1][firstTank+t]=amount;
            }
        }
        for(int t=0;t<count;t++) remaining[firstTank+t][sink]=fluids.get(t).getAmount();
        int[] parent=new int[sink+1],queue=new int[sink+1];
        while(true) {
            Arrays.fill(parent,-1); parent[0]=0; queue[0]=0;
            int end=1;
            for(int k=0;k<end && parent[sink]<0;k++) {
                int from=queue[k];
                for(int to=1;to<=sink;to++) if(parent[to]<0 && remaining[from][to]>0) {
                    parent[to]=from; queue[end++]=to;
                }
            }
            if(parent[sink]<0) break;
            int flow=Integer.MAX_VALUE;
            for(int v=sink;v!=0;v=parent[v]) flow=Math.min(flow,remaining[parent[v]][v]);
            for(int v=sink;v!=0;v=parent[v]) {
                remaining[parent[v]][v]-=flow; remaining[v][parent[v]]+=flow;
            }
        }
        int[] drained=new int[count];
        for(int i=0;i<inputs.size();i++) {
            if(remaining[0][i+1]!=0) return null;
            if(inputs.get(i).consumed()) for(int t=0;t<count;t++) drained[t]+=remaining[firstTank+t][i+1];
        }
        return drained;
    }
}
