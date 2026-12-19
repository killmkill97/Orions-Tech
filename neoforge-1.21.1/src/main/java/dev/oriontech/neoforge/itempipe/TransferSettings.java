package dev.oriontech.neoforge.itempipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import dev.oriontech.neoforge.pipe.IndexedFluidInput;

/** 로봇팔과 펌프의 면별 설정. 슬롯 -1은 해당 면에 노출된 인벤토리 전체를 뜻한다. */
public final class TransferSettings {
    public static final int ALL = -1;
    public static final int[] UNITS = {1, 20, 1200, 72000};
    public int ticks, unit = 1, amount = 1;
    public boolean exact = true;
    public final Limit[] limits = new Limit[9];

    public int pausedTicks=20;
    public static final class Limit {
        public static final int KEYS=9;
        private final ItemStack[] items=new ItemStack[KEYS];
        private final FluidStack[] fluids=new FluidStack[KEYS];
        public int slot=ALL,count=1;
        public boolean data,whitelist=true;
        private int keys;

        public Limit() {
            java.util.Arrays.fill(items,ItemStack.EMPTY);
            java.util.Arrays.fill(fluids,FluidStack.EMPTY);
        }
        public Limit(ItemStack item,FluidStack fluid,int slot,int count,boolean data) {
            this();
            set(0,item,fluid);
            this.slot=slot;this.count=count;this.data=data;
        }
        public Limit copy() {
            var copy=new Limit();
            copy.slot=slot;copy.count=count;copy.data=data;copy.whitelist=whitelist;
            for(int i=0;i<KEYS;i++)copy.set(i,items[i],fluids[i]);
            return copy;
        }
        public void set(int i,ItemStack item,FluidStack fluid) {
            if(!items[i].isEmpty()||!fluids[i].isEmpty())keys--;
            items[i]=item.isEmpty()?ItemStack.EMPTY:item.copyWithCount(1);
            fluids[i]=fluid.isEmpty()?FluidStack.EMPTY:canonical(fluid).copyWithAmount(1);
            if(!items[i].isEmpty()||!fluids[i].isEmpty())keys++;
        }
        public ItemStack item(int i){return items[i];}
        public FluidStack fluid(int i){return fluids[i];}
        public int slot(){return slot;}
        public int count(){return count;}
        public boolean hasKeys(){return keys>0;}
        public boolean active(){return !whitelist||hasKeys();}
        boolean contains(ItemStack stack){
            for(var key:items)if(!key.isEmpty() && same(key,stack,data))return true;
            return false;
        }
        boolean contains(FluidStack stack){
            for(var key:fluids)if(!key.isEmpty() && same(key,stack,data))return true;
            return false;
        }
        private void readKey(CompoundTag tag,HolderLookup.Provider lookup){
            int index=tag.getInt("Key");
            if(index<0||index>=KEYS)return;
            set(index,ItemStack.parseOptional(lookup,tag.getCompound("Item")),FluidStack.parseOptional(lookup,tag.getCompound("Fluid")));
        }
    }
    private static boolean same(ItemStack a,ItemStack b,boolean data){
        return !b.isEmpty() && (data?ItemStack.isSameItemSameComponents(a,b):a.is(b.getItem()));
    }
    // 슈퍼 탱크와 같이 흐르는 물·용암도 원천과 같은 재고로 센다.
    public static FluidStack canonical(FluidStack stack){
        if(stack.isEmpty())return FluidStack.EMPTY;
        var fluid=stack.getFluid();
        if(!(fluid instanceof net.minecraft.world.level.material.FlowingFluid flowing) || flowing.getSource()==fluid)return stack;
        var result=new FluidStack(flowing.getSource(),stack.getAmount());
        result.applyComponents(stack.getComponents().asPatch());
        return result;
    }
    private static boolean same(FluidStack a,FluidStack b,boolean data){
        if(b.isEmpty())return false;
        var key=canonical(b);
        return data?FluidStack.isSameFluidSameComponents(a,key):a.getFluid()==key.getFluid();
    }

    public static int rate(int base, int tier, boolean fluid) {
        return fluid ? (int)Math.round(base * ItemPipeMaterial.multiplier(tier)) : ItemPipeMaterial.amount(base,tier);
    }
    public static int maximum(int base, int tier, boolean fluid, int ticks) {
        long total = (long)rate(base,tier,fluid) * ticks;
        return (int)Math.min(Integer.MAX_VALUE, fluid ? total : total / ItemPipeMaterial.interval(tier));
    }
    public int batch(int base, int tier, boolean fluid) {
        return ticks > 0 ? Math.min(amount,maximum(base,tier,fluid,ticks)) : rate(base,tier,fluid);
    }

    // 목록은 상한의 적용 대상만 정한다. 겹치는 규칙은 남은 여유가 가장 작은 쪽을 따른다.
    public int itemRoom(IItemHandler handler, ItemStack type, int slot, int offered) {
        for(var rule:limits) {
            if(rule==null || !rule.active() || rule.slot!=slot)continue;
            if(rule.contains(type)!=rule.whitelist)continue;
            long room=rule.count;
            int end=slot==ALL?handler.getSlots():slot+1;
            for(int i=Math.max(0,slot);i<end && room>0;i++) {
                var stored=handler.getStackInSlot(i);
                if(same(type,stored,rule.data))room-=handler instanceof StockCount counted?counted.storedCount(i):stored.getCount();
            }
            if(room<=0)return 0;
            offered=(int)Math.min(offered,room);
        }
        return offered;
    }

    public static boolean indexed(IFluidHandler handler) {
        return handler instanceof IndexedFluidInput || handler.getTanks()==1;
    }
    private int fluidRoom(IFluidHandler handler,FluidStack type,int slot,int offered){
        for(var rule:limits) {
            if(rule==null || !rule.active() || rule.slot!=slot)continue;
            if(rule.contains(type)!=rule.whitelist)continue;
            long room=rule.count;
            int end=slot==ALL?handler.getTanks():slot+1;
            for(int i=Math.max(0,slot);i<end && room>0;i++) {
                var stored=handler.getFluidInTank(i);
                if(same(type,stored,rule.data))room-=stored.getAmount();
            }
            if(room<=0)return 0;
            offered=(int)Math.min(offered,room);
        }
        return offered;
    }
    public int fill(IFluidHandler handler, FluidStack stack, IFluidHandler.FluidAction action) {
        if(stack.isEmpty())return 0;
        var key=canonical(stack);
        int max=fluidRoom(handler,key,ALL,stack.getAmount());
        if(max<=0)return 0;
        boolean individual=false;
        for(var rule:limits)if(rule!=null&&rule.active()&&rule.slot!=ALL&&rule.contains(key)==rule.whitelist){individual=true;break;}
        if(!individual)return handler.fill(stack.copyWithAmount(max),action);
        if(!indexed(handler))return 0;
        for(int i=0;i<handler.getTanks();i++){
            if(!handler.isFluidValid(i,stack))continue;
            int room=fluidRoom(handler,key,i,max);
            if(room<=0)continue;
            int filled=handler instanceof IndexedFluidInput indexed
                    ?indexed.fillTank(i,stack.copyWithAmount(room),action)
                    :handler.fill(stack.copyWithAmount(room),action);
            if(filled>0)return filled;
        }
        return 0;
    }

    public void save(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putInt("PausedPeriod",pausedTicks);tag.putInt("Period",ticks); tag.putInt("Unit",unit); tag.putInt("Amount",amount); tag.putBoolean("Exact",exact);
        var list = new ListTag();
        for (int i=0; i<limits.length; i++) {
            var limit = limits[i];
            if (limit == null) continue;
            var row = new CompoundTag();
            row.putInt("Index",i); row.putInt("Slot",limit.slot); row.putInt("Count",limit.count);
            row.putBoolean("Data",limit.data);
            row.putBoolean("Whitelist",limit.whitelist);
            var keys=new ListTag();
            for(int k=0;k<Limit.KEYS;k++){
                if(limit.items[k].isEmpty()&&limit.fluids[k].isEmpty())continue;
                var key=new CompoundTag();
                key.putInt("Key",k);
                if(!limit.items[k].isEmpty())key.put("Item",limit.items[k].save(lookup));
                if(!limit.fluids[k].isEmpty())key.put("Fluid",limit.fluids[k].save(lookup));
                keys.add(key);
            }
            row.put("Keys",keys);
            list.add(row);
        }
        tag.put("StockLimits",list);
    }
    public void load(CompoundTag tag, HolderLookup.Provider lookup) {
        pausedTicks=tag.contains("PausedPeriod")?Math.max(1,tag.getInt("PausedPeriod")):20;
        ticks = Math.max(0,tag.getInt("Period"));
        unit = ticks==0 && !tag.contains("PausedPeriod")?1:Math.clamp(tag.getInt("Unit"),0,UNITS.length-1);
        amount = Math.max(1,tag.getInt("Amount"));
        exact = !tag.contains("Exact") || tag.getBoolean("Exact");
        java.util.Arrays.fill(limits,null);
        for (var value : tag.getList("StockLimits",Tag.TAG_COMPOUND)) {
            var row = (CompoundTag)value;
            int i = row.getInt("Index");
            if (i<0 || i>=limits.length) continue;
            var rule=new Limit();
            rule.slot=Math.max(ALL,row.getInt("Slot"));
            rule.count=Math.max(0,row.getInt("Count"));
            rule.data=row.getBoolean("Data");
            rule.whitelist=!row.contains("Whitelist")||row.getBoolean("Whitelist");
            if(row.contains("Keys"))for(var key:row.getList("Keys",Tag.TAG_COMPOUND))rule.readKey((CompoundTag)key,lookup);
            else rule.readKey(row,lookup);
            limits[i]=rule;
        }
    }
}
