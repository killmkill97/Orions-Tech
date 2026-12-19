package dev.oriontech.neoforge.filter;

import net.neoforged.neoforge.fluids.FluidStack;
import java.util.*;
import java.util.function.*;

/** Plan every guaranteed fluid together before committing. A tank can hold one fluid/component key. */
public final class FluidOutputPlan {
    public record Port(Supplier<FluidStack> read,Consumer<FluidStack> write,Predicate<FluidStack> accepts,int capacity){}
    private FluidOutputPlan(){}
    public static List<FluidStack> plan(List<Port> ports,List<FluidStack> outputs){
        var types=new ArrayList<FluidStack>();var amounts=new ArrayList<Long>();
        for(var output:outputs){if(output.isEmpty())continue;int found=-1;for(int i=0;i<types.size();i++)if(FluidStack.isSameFluidSameComponents(types.get(i),output)){found=i;break;}
            if(found<0){types.add(output.copyWithAmount(1));amounts.add((long)output.getAmount());}else amounts.set(found,amounts.get(found)+output.getAmount());}
        long[] left=amounts.stream().mapToLong(Long::longValue).toArray();
        var tanks=new ArrayList<FluidStack>();for(var p:ports)tanks.add(p.read.get().copy());
        for(int s=0;s<tanks.size();s++)if(!tanks.get(s).isEmpty())for(int t=0;t<types.size();t++)if(left[t]>0&&ports.get(s).accepts.test(types.get(t))&&FluidStack.isSameFluidSameComponents(tanks.get(s),types.get(t))){int n=(int)Math.min(left[t],Math.max(0L,(long)ports.get(s).capacity-tanks.get(s).getAmount()));tanks.get(s).grow(n);left[t]-=n;}
        return assign(ports,tanks,types,left,new HashSet<>())?tanks:null;
    }
    private static boolean assign(List<Port> ports,List<FluidStack> tanks,List<FluidStack> types,long[] left,Set<String> failed){
        int chosen=-1,fewest=Integer.MAX_VALUE;
        for(int t=0;t<types.size();t++)if(left[t]>0){int count=0;long space=0;for(int s=0;s<tanks.size();s++)if(tanks.get(s).isEmpty()&&ports.get(s).capacity>0&&ports.get(s).accepts.test(types.get(t))){count++;space+=ports.get(s).capacity;}if(space<left[t])return false;if(count<fewest){fewest=count;chosen=t;}}
        if(chosen<0)return true;
        String key=Arrays.toString(left)+tanks.stream().map(s->s.isEmpty()?"0":"1").reduce("",String::concat);if(failed.contains(key))return false;
        var type=types.get(chosen);Set<String> equivalent=new HashSet<>();
        for(int s=0;s<tanks.size();s++)if(tanks.get(s).isEmpty()&&ports.get(s).capacity>0&&ports.get(s).accepts.test(type)){
            String signature=""+ports.get(s).capacity;for(var other:types)signature+=ports.get(s).accepts.test(other)?"1":"0";if(!equivalent.add(signature))continue;
            int n=(int)Math.min(left[chosen],ports.get(s).capacity);tanks.set(s,type.copyWithAmount(n));left[chosen]-=n;if(assign(ports,tanks,types,left,failed))return true;left[chosen]+=n;tanks.set(s,FluidStack.EMPTY);
        }
        failed.add(key);return false;
    }
    public static boolean apply(List<Port> ports,List<FluidStack> outputs,boolean execute){var plan=plan(ports,outputs);if(plan==null)return false;if(execute)for(int i=0;i<ports.size();i++){var old=ports.get(i).read.get();var next=plan.get(i);if(old.getAmount()!=next.getAmount()||!FluidStack.isSameFluidSameComponents(old,next))ports.get(i).write.accept(next);}return true;}
    public static List<Port> hatches(List<dev.kmutliblock.block.entity.FluidHatchBlockEntity> hatches){var ports=new ArrayList<Port>();for(var h:hatches)ports.add(new Port(h::storedFluid,next->{int delta=next.getAmount()-h.storedFluid().getAmount();if(delta>0&&h.fillFluid(next.copyWithAmount(delta),true)!=delta)throw new IllegalStateException("Validated fluid hatch changed during output commit");},f->FluidFilters.allows(h,0,f)&&h.getFluidHandler().isFluidValid(0,f),(int)Math.min(Integer.MAX_VALUE,h.capacityMb())));return ports;}
}
