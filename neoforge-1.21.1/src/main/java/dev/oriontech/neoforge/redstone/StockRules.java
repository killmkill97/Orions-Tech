package dev.oriontech.neoforge.redstone;

import dev.oriontech.neoforge.machine.SingleMachineBlockEntity;
import dev.oriontech.neoforge.superstorage.SuperChestBlockEntity;
import dev.oriontech.neoforge.superstorage.SuperTankBlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import java.util.Objects;

/** One latch per occupied setting. A null resource matches every type, slot -1 sums the whole inventory. */
public final class StockRules {
    public static final int SIZE=9;
    public record Rule(boolean fluid,ResourceLocation id,int slot,boolean reverse,long start,long stop) {
        public boolean valid(int items,int tanks){
            int size=fluid?tanks:items;
            if(size==0 || slot< -1 || slot>=size || start<0 || stop<0 || (reverse?start>stop:start<stop))return false;
            return id==null || (fluid ? BuiltInRegistries.FLUID.get(id)!=Fluids.EMPTY : BuiltInRegistries.ITEM.get(id)!=Items.AIR);
        }
        // Equal thresholds are the original single-limit representation in saved worlds.
        public boolean hysteresis(){return start!=stop;}
        public boolean test(long value,boolean previous){
            if(!previous || !hysteresis())return reverse?value<=start:value>=start;
            return reverse?value<stop:value>stop;
        }
        long count(BlockEntity host){
            if(host instanceof ControlHatch.Entity hatch)return hatch.buses.count(this);
            if(host instanceof SuperChestBlockEntity chest)
                return !fluid && (id==null || chest.stores(BuiltInRegistries.ITEM.get(id)))?chest.storedCount():0;
            if(host instanceof SuperTankBlockEntity tank)
                return fluid && (id==null || tank.stores(BuiltInRegistries.FLUID.get(id)))?tank.amount():0;
            if(!(host instanceof SingleMachineBlockEntity machine))return 0;
            int size=fluid?machine.fluids().getTanks():machine.getContainerSize();
            if(slot>=size)return 0;
            var filter=fluid || id==null?null:BuiltInRegistries.ITEM.get(id);
            var liquid=!fluid || id==null?null:BuiltInRegistries.FLUID.get(id);
            long count=0;
            for(int i=slot<0?0:slot;i<(slot<0?size:slot+1);i++){
                if(fluid){
                    var stack=machine.fluids().tank(i).getFluid();
                    if(liquid==null || stack.getFluid()==liquid)count+=stack.getAmount();
                }else{
                    var stack=machine.getItem(i);
                    if(filter==null || stack.is(filter))count+=stack.getCount();
                }
            }
            return count;
        }
        void write(RegistryFriendlyByteBuf buf){
            buf.writeBoolean(fluid);buf.writeNullable(id,(b,key)->b.writeResourceLocation(key));
            buf.writeVarInt(slot);buf.writeBoolean(reverse);buf.writeVarLong(start);buf.writeVarLong(stop);
        }
        static Rule read(net.minecraft.network.FriendlyByteBuf buf){
            return new Rule(buf.readBoolean(),buf.readNullable(b->b.readResourceLocation()),buf.readVarInt(),
                    buf.readBoolean(),buf.readVarLong(),buf.readVarLong());
        }
    }

    private final Rule[] rules=new Rule[SIZE];
    private boolean all;
    private int latched;

    public boolean all(){return all;}
    public void all(boolean value){all=value;}
    public Rule get(int index){return rules[index];}
    public void set(int index,Rule value){
        if(!Objects.equals(value,rules[index]))latched&=~(1<<index);
        rules[index]=value;
    }
    public void reset(){latched=0;}
    int mask(){return latched;}
    boolean update(BlockEntity host){
        int used=0;
        for(int i=0;i<SIZE;i++){
            var rule=rules[i];
            if(rule==null)continue;
            int bit=1<<i;
            used|=bit;
            long count=rule.count(host);
            if(count>=0 && rule.test(count,(latched&bit)!=0))latched|=bit;
            else latched&=~bit;
        }
        return used!=0 && (all?latched==used:latched!=0);
    }
    void write(RegistryFriendlyByteBuf buf){
        buf.writeBoolean(all);
        for(var rule:rules)buf.writeNullable(rule,(b,r)->r.write(buf));
    }
    static StockRules read(RegistryFriendlyByteBuf buf){
        var stock=new StockRules();
        stock.all=buf.readBoolean();
        for(int i=0;i<SIZE;i++)stock.rules[i]=buf.readNullable(Rule::read);
        return stock;
    }
    CompoundTag save(){
        var tag=new CompoundTag();
        tag.putBoolean("All",all);
        for(int i=0;i<SIZE;i++){
            var rule=rules[i];
            if(rule==null)continue;
            var entry=new CompoundTag();
            entry.putBoolean("Fluid",rule.fluid);
            if(rule.id!=null)entry.putString("Id",rule.id.toString());
            entry.putInt("Slot",rule.slot);
            entry.putBoolean("Reverse",rule.reverse);
            entry.putLong("Start",rule.start);
            entry.putLong("Stop",rule.stop);
            entry.putBoolean("On",(latched&1<<i)!=0);
            tag.put(Integer.toString(i),entry);
        }
        return tag;
    }
    static StockRules load(CompoundTag tag){
        var stock=new StockRules();
        stock.all=tag.getBoolean("All");
        for(int i=0;i<SIZE;i++){
            var entry=tag.getCompound(Integer.toString(i));
            if(entry.isEmpty())continue;
            var id=entry.contains("Id")?ResourceLocation.tryParse(entry.getString("Id")):null;
            if(entry.contains("Id") && id==null)continue;
            var rule=new Rule(entry.getBoolean("Fluid"),id,entry.getInt("Slot"),entry.getBoolean("Reverse"),
                    entry.getLong("Start"),entry.getLong("Stop"));
            if(!rule.valid(Integer.MAX_VALUE,Integer.MAX_VALUE))continue;
            stock.rules[i]=rule;
            if(entry.getBoolean("On"))stock.latched|=1<<i;
        }
        return stock;
    }
}
