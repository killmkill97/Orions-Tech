package dev.oriontech.neoforge.filter;

import net.minecraft.world.item.ItemStack;
import java.util.*;
import java.util.function.*;

/** Whole-output allocation. Empty slots belong to a single item type; backtracking prevents greedy dead ends. */
public final class OutputPlan {
    public record Port(Supplier<ItemStack> read,Consumer<ItemStack> write,Predicate<ItemStack> accepts,int limit,boolean bulk){
        public Port(Supplier<ItemStack> read,Consumer<ItemStack> write,Predicate<ItemStack> accepts,int limit){this(read,write,accepts,limit,false);}
    }
    static int limit(Port port,ItemStack type){return port.bulk?port.limit:Math.min(port.limit,type.getMaxStackSize());}
    private OutputPlan(){}
    public static List<ItemStack> plan(List<Port> ports,List<ItemStack> outputs){
        var types=new ArrayList<ItemStack>();var amounts=new ArrayList<Long>();
        for(var output:outputs){if(output.isEmpty())continue;int same=-1;for(int i=0;i<types.size();i++)if(ItemStack.isSameItemSameComponents(types.get(i),output)){same=i;break;}if(same>=0)amounts.set(same,Math.addExact(amounts.get(same),(long)output.getCount()));else{types.add(output.copyWithCount(1));amounts.add((long)output.getCount());}}
        var slots=new ArrayList<ItemStack>();for(var port:ports)slots.add(port.read.get().copy());
        long[] left=amounts.stream().mapToLong(Long::longValue).toArray();
        // Existing matching stacks cannot help any other type, so fill those first.
        for(int s=0;s<slots.size();s++)if(!slots.get(s).isEmpty())for(int t=0;t<types.size();t++)if(left[t]>0&&ports.get(s).accepts.test(types.get(t))&&ItemStack.isSameItemSameComponents(slots.get(s),types.get(t))){int n=(int)Math.min(left[t],Math.max(0,limit(ports.get(s),types.get(t))-slots.get(s).getCount()));slots.get(s).grow(n);left[t]-=n;}
        return assign(ports,slots,types,left,new HashSet<>())?slots:null;
    }
    private static boolean assign(List<Port> ports,List<ItemStack> slots,List<ItemStack> types,long[] left,Set<String> failed){
        int chosen=-1,fewest=Integer.MAX_VALUE;
        for(int t=0;t<types.size();t++)if(left[t]>0){int count=0;long space=0;for(int s=0;s<slots.size();s++)if(slots.get(s).isEmpty()&&ports.get(s).accepts.test(types.get(t))){count++;space+=limit(ports.get(s),types.get(t));}if(space<left[t])return false;if(count<fewest){fewest=count;chosen=t;}}
        if(chosen<0)return true;
        String key=Arrays.toString(left)+slots.stream().map(s->s.isEmpty()?"0":"1").reduce("",String::concat);if(failed.contains(key))return false;
        var type=types.get(chosen);Set<String> equivalent=new HashSet<>();
        for(int s=0;s<slots.size();s++)if(slots.get(s).isEmpty()&&ports.get(s).accepts.test(type)){
            String signature=""+ports.get(s).limit;for(var other:types)signature+=ports.get(s).accepts.test(other)?"1":"0";if(!equivalent.add(signature))continue;
            int n=(int)Math.min(left[chosen],limit(ports.get(s),type));if(n<=0)continue;
            slots.set(s,type.copyWithCount(n));left[chosen]-=n;if(assign(ports,slots,types,left,failed))return true;left[chosen]+=n;slots.set(s,ItemStack.EMPTY);
        }
        failed.add(key);return false;
    }
    public static boolean apply(List<Port> ports,List<ItemStack> outputs,boolean execute){var plan=plan(ports,outputs);if(plan==null)return false;if(execute)for(int i=0;i<ports.size();i++){if(!ItemStack.matches(ports.get(i).read.get(),plan.get(i)))ports.get(i).write.accept(plan.get(i));};return true;}
    public static List<Port> buses(List<dev.kmutliblock.block.entity.ItemBusBlockEntity> buses){var ports=new ArrayList<Port>();for(var bus:buses)for(int i=0;i<bus.getContainerSize();i++){final int s=i;ports.add(new Port(()->bus.getItem(s),stack->bus.setItem(s,stack),stack->SlotFilters.allows((net.minecraft.world.level.block.entity.BlockEntity)bus,s,stack),bus.getMaxStackSize(),bus.bulkCapacity()>0));}return ports;}
}
