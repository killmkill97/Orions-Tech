package dev.oriontech.neoforge.itempipe;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenCustomHashMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.neoforged.neoforge.items.IItemHandler;
import java.util.function.Consumer;

/** 한 대상에만 전송한다. 외부 핸들러의 실제 반환량을 기준으로 잔량을 환원한다. */
public final class ItemPipeTransfer {
    // Count partial batches in one pass instead of rescanning the inventory for every rejected type.
    static Object2IntMap<ItemStack> batchCounts(IItemHandler source,int start,int limit){
        var counts=new Object2IntOpenCustomHashMap<ItemStack>(ItemStackLinkedSet.TYPE_AND_TAG);
        for(int slot=start,slots=source.getSlots();slot<slots;slot++){
            var stack=source.extractItem(slot,limit,true);
            if(stack.isEmpty())continue;
            int count=counts.getInt(stack);
            if(count<limit)counts.put(stack,count+Math.min(limit-count,stack.getCount()));
        }
        return counts;
    }
    public static int available(IItemHandler source,ItemStack type,int limit){int count=0;for(int slot=0;slot<source.getSlots()&&count<limit;slot++){var stack=source.extractItem(slot,limit-count,true);if(ItemStack.isSameItemSameComponents(stack,type))count+=stack.getCount();}return count;}
    public static int capacity(IItemHandler target,ItemStack type,int limit){return limit-insert(target,type.copyWithCount(limit),true).getCount();}
    public static ItemStack insert(IItemHandler target,ItemStack stack,boolean simulate){for(int slot=0;slot<target.getSlots()&&!stack.isEmpty();slot++)stack=target.insertItem(slot,stack,simulate);return stack;}
    public static int insertLimited(IItemHandler target, ItemStack type, int amount, boolean simulate, RobotArmSettings arm) {
        if (arm == null) return amount-insert(target,type.copyWithCount(amount),simulate).getCount();
        if(!arm.allows(type))return 0;
        int remaining=arm.transfer.itemRoom(target,type,TransferSettings.ALL,amount);
        int accepted=0;
        for(int i=0;i<target.getSlots() && remaining>0;i++){
            int offered=arm.transfer.itemRoom(target,type,i,remaining);
            if(offered<=0)continue;
            int moved=offered-target.insertItem(i,type.copyWithCount(offered),simulate).getCount();
            accepted+=moved;
            remaining-=moved;
        }
        return accepted;
    }
    public static double occupancy(IItemHandler target,ItemStack incoming){
        double used=0;int slots=0;
        for(int slot=0;slot<target.getSlots();slot++)if(target.isItemValid(slot,incoming)){
            var stack=target.getStackInSlot(slot);int capacity=Math.min(target.getSlotLimit(slot),stack.isEmpty()?incoming.getMaxStackSize():stack.getMaxStackSize());
            if(capacity>0){used+=Math.min(1,stack.getCount()/(double)capacity);slots++;}
        }return slots==0?1:used/slots;
    }
    public static int move(IItemHandler source,IItemHandler target,ItemStack type,int limit,Consumer<ItemStack> recovery){
        return move(source,target,type,limit,recovery,null);
    }
    public static int move(IItemHandler source,IItemHandler target,ItemStack type,int limit,Consumer<ItemStack> recovery,RobotArmSettings arm){
        int amount=Math.min(available(source,type,limit),insertLimited(target,type,limit,true,arm));int sent=0;
        for(int slot=0;slot<source.getSlots()&&amount>0;slot++){
            var preview=source.extractItem(slot,amount,true);if(!ItemStack.isSameItemSameComponents(type,preview))continue;
            var extracted=source.extractItem(slot,Math.min(amount,preview.getCount()),false);if(extracted.isEmpty())continue;
            if(!ItemStack.isSameItemSameComponents(type,extracted)){recovery.accept(extracted);break;}
            int delivered=insertLimited(target,extracted,extracted.getCount(),false,arm);
            var rest=extracted.copyWithCount(extracted.getCount()-delivered);sent+=delivered;amount-=extracted.getCount();
            if(!rest.isEmpty()){rest=source.insertItem(slot,rest,false);if(!rest.isEmpty())recovery.accept(rest);break;}
        }return sent;
    }
    private ItemPipeTransfer(){}
}
