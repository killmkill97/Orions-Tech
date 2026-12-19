package dev.oriontech.neoforge.me.ae2;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import dev.oriontech.neoforge.me.*;
import java.lang.reflect.Method;
import java.util.*;
import org.slf4j.LoggerFactory;
import net.minecraft.server.level.ServerLevel;

/** Returns only queued inputs owned by the canceled CPU job. */
public final class AeCraftingCancellation {
    private static final org.slf4j.Logger LOGGER=LoggerFactory.getLogger(AeCraftingCancellation.class);
    private record SlotRef(MeDeviceData data,UUID device,int slot){}
    private record Portion(SlotRef ref,MeKey key,long amount){}
    private record BufferKey(MeDeviceData data,int slot,MeKey key){}

    public static boolean allowCancel(Object cpu) {
        UUID craft=null;
        List<Portion> portions=new ArrayList<>();
        List<Portion> extracted=new ArrayList<>();
        var acceptedByPortion=new IdentityHashMap<Portion,Long>();
        boolean[] storageTouched={false},restorationStarted={false};
        try {
            Object job=AeCraftingContext.field(cpu,"job");
            if(job==null)return true;
            Object link=AeCraftingContext.field(job,"link");
            Object id=link==null?null:link.getClass().getMethod("getCraftingID").invoke(link);
            if(!(id instanceof UUID value))throw new IllegalStateException("AE2 crafting job has no stable ID");
            craft=value;
            Object cluster=AeCraftingContext.field(cpu,"cluster");
            Object levelValue=invoke(cluster,"getLevel");
            if(!(levelValue instanceof ServerLevel level))throw new IllegalStateException("Crafting CPU level is unavailable");

            dev.oriontech.neoforge.me.module.ModuleLedger.get(level).cancel(craft);
            var index=MeCraftingIndex.get(level);
            for(var device:index.devices(craft)){
                var data=MeDeviceData.get(level,device);
                boolean found=false;
                for(int slot=0;slot<18;slot++){
                    var slotRef=new SlotRef(data,device,slot);
                    for(var owner:data.ownedInputs(slot))if(craft.equals(owner.craftId())&&owner.amount()>0){
                        found=true;
                        if(owner.key()==null||owner.unresolved()!=null){
                            portions.add(new Portion(slotRef,null,owner.amount()));
                            continue;
                        }
                        portions.add(new Portion(slotRef,owner.key(),owner.amount()));
                    }
                }
                if(!found)index.refresh(craft,device,false);
            }
            if(portions.isEmpty()){clearPending(level,craft,index);return true;}

            var totals=new HashMap<MeKey,Long>();
            for(var portion:portions){
                if(portion.key()==null)return defer(craft,portions,"unresolved input key");
                totals.merge(portion.key(),portion.amount(),Math::addExact);
            }
            var slotKeys=new HashSet<BufferKey>();
            for(var portion:portions){var ref=portion.ref();if(!slotKeys.add(new BufferKey(ref.data(),ref.slot(),portion.key())))continue;long owned=ref.data().ownedTotal(ref.slot(),portion.key());if(owned>ref.data().inputs[ref.slot()].count(portion.key()))return defer(craft,portions,"owned inputs exceed the saved buffer");}

            Object gridValue=invoke(cluster,"getGrid");
            if(!(gridValue instanceof IGrid grid))return defer(craft,portions,"ME grid is offline");
            IActionSource source=(IActionSource)invoke(cluster,"getSrc");
            var storage=grid.getStorageService().getInventory();
            for(var entry:totals.entrySet()){
                AEKey key=AeMeBridge.key(entry.getKey());
                if(key==null||storage.insert(key,entry.getValue(),Actionable.SIMULATE,source)<entry.getValue())
                    return defer(craft,portions,"ME storage has no room for all pending inputs");
            }

            for(var portion:portions){
                if(!portion.ref().data().extractOwned(portion.ref().slot(),craft,portion.key(),portion.amount())){
                    restore(extracted,craft);
                    return defer(craft,portions,"pattern buffer changed during cancellation");
                }
                extracted.add(portion);
            }
            indexDevices(level,portions);

            boolean failed=false;
            for(var entry:totals.entrySet()){
                long accepted=0;
                AEKey key=AeMeBridge.key(entry.getKey());
                try { storageTouched[0]=true;accepted=Math.clamp(storage.insert(key,entry.getValue(),Actionable.MODULATE,source),0,entry.getValue()); }
                catch(RuntimeException exception){LOGGER.error("ME pending-input return failed; remaining inputs will stay in their pattern buffer",exception);failed=true;}
                long left=accepted;
                for(var portion:portions)if(left>0&&portion.key().equals(entry.getKey())){
                    long take=Math.min(left,portion.amount());
                    acceptedByPortion.put(portion,take);
                    left-=take;
                }
                if(accepted<entry.getValue())failed=true;
            }

            restorationStarted[0]=true;
            for(var portion:portions){
                long accepted=acceptedByPortion.getOrDefault(portion,0L);
                if(accepted<portion.amount())portion.ref().data().restoreOwned(portion.ref().slot(),craft,portion.key(),portion.amount()-accepted);
            }
            indexDevices(level,portions);
            if(failed){setPending(craft,portions,true);return false;}
            setPending(craft,portions,false);
            return true;
        } catch(ReflectiveOperationException|RuntimeException exception) {
            LOGGER.error("Could not safely return ME pattern inputs before canceling an AE2 crafting job; keeping the CPU job active",exception);
            if(craft!=null&&!portions.isEmpty())try{if(!storageTouched[0])restore(extracted,craft);else if(!restorationStarted[0])restoreUnaccepted(extracted,craft,acceptedByPortion);setPending(craft,portions,true);}catch(RuntimeException recovery){LOGGER.error("ME input recovery after cancellation error also failed",recovery);}
            return false;
        }
    }

    /** A vetoed user cancel is retried on subsequent CPU ticks and survives a world restart. */
    public static boolean retryDeferred(Object cpu){
        if(!isDeferred(cpu))return false;
        try { invoke(cpu,"cancel"); }
        catch(ReflectiveOperationException|RuntimeException exception){LOGGER.error("Could not retry deferred AE2 crafting cancellation; CPU remains frozen with its job visible",exception);}
        return true;
    }

    public static boolean isDeferred(Object cpu){
        try {
            Object job=AeCraftingContext.field(cpu,"job");
            if(job==null)return false;
            Object link=AeCraftingContext.field(job,"link");
            Object id=link==null?null:link.getClass().getMethod("getCraftingID").invoke(link);
            if(!(id instanceof UUID craft))return false;
            Object cluster=AeCraftingContext.field(cpu,"cluster");
            Object levelValue=invoke(cluster,"getLevel");
            if(!(levelValue instanceof ServerLevel level))return false;
            var index=MeCraftingIndex.get(level);
            for(var device:index.devices(craft)){
                var data=MeDeviceData.get(level,device);
                for(int slot=0;slot<18;slot++)if(data.hasCancelPending(slot,craft))return true;
            }
        } catch(ReflectiveOperationException|RuntimeException exception){LOGGER.error("Could not read deferred AE2 cancellation state",exception);}
        return false;
    }

    private static boolean defer(UUID craft,List<Portion> portions,String reason){
        LOGGER.debug("Deferring cancellation of ME crafting job {}: {}",craft,reason);
        setPending(craft,portions,true);
        return false;
    }

    private static void setPending(UUID craft,List<Portion> portions,boolean pending){
        var updated=Collections.newSetFromMap(new IdentityHashMap<SlotRef,Boolean>());
        for(var portion:portions){var ref=portion.ref();if(!updated.add(ref))continue;boolean old=ref.data().hasCancelPending(ref.slot(),craft);if(old==pending)continue;ref.data().setCancelPending(ref.slot(),craft,pending);ref.data().patternsRevision++;ref.data().changed();}
    }

    private static void indexDevices(ServerLevel level,List<Portion> portions){
        var seen=new HashSet<UUID>();
        for(var portion:portions)if(seen.add(portion.ref().device()))portion.ref().data().indexOwned(level,portion.ref().device());
    }

    private static void clearPending(ServerLevel level,UUID craft,MeCraftingIndex index){
        for(var device:index.devices(craft)){var data=MeDeviceData.get(level,device);for(int slot=0;slot<18;slot++)if(data.hasCancelPending(slot,craft)){data.setCancelPending(slot,craft,false);data.patternsRevision++;data.changed();}index.refresh(craft,device,data.hasOwnedInputs(craft));}
    }

    private static void restore(List<Portion> portions,UUID craft){
        for(var portion:portions)if(portion.key()!=null)portion.ref().data().restoreOwned(portion.ref().slot(),craft,portion.key(),portion.amount());
    }

    private static void restoreUnaccepted(List<Portion> portions,UUID craft,Map<Portion,Long> accepted){
        for(var portion:portions){long amount=portion.amount()-accepted.getOrDefault(portion,0L);if(amount>0)portion.ref().data().restoreOwned(portion.ref().slot(),craft,portion.key(),amount);}
    }

    private static Object invoke(Object instance,String name)throws ReflectiveOperationException{
        if(instance==null)throw new IllegalStateException("AE2 crafting CPU is detached");
        Method method=instance.getClass().getMethod(name);
        return method.invoke(instance);
    }

    private AeCraftingCancellation(){}
}
