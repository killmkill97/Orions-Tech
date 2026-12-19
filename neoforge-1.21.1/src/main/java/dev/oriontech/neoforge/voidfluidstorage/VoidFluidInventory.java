package dev.oriontech.neoforge.voidfluidstorage;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.*;

/** Authoritative mB quantities are separate from amount-one fluid keys. Returned stacks are copies. */
public final class VoidFluidInventory {
    public static final int SLOTS=360, LIMIT=Integer.MAX_VALUE;
    private final FluidStack[] keys=new FluidStack[SLOTS];
    private final int[] counts=new int[SLOTS];
    private final long[] versions=new long[SLOTS],keyVersions=new long[SLOTS];
    private final CompoundTag[] quarantined=new CompoundTag[SLOTS];
    private final Runnable dirty;
    private HolderLookup.Provider persistenceLookup;
    public VoidFluidInventory(Runnable dirty){this.dirty=dirty;Arrays.fill(keys,FluidStack.EMPTY);}
    public synchronized void persistence(HolderLookup.Provider lookup){persistenceLookup=lookup;}
    private boolean persistent(FluidStack key){
        if(persistenceLookup==null)return true;
        try{var one=key.copyWithAmount(1);return FluidStack.matches(one,FluidStack.parse(persistenceLookup,one.save(persistenceLookup)).orElse(FluidStack.EMPTY));}
        catch(RuntimeException e){return false;}
    }
    public static boolean valid(int slot){return slot>=0&&slot<SLOTS;}
    public synchronized FluidStack key(int slot){return valid(slot)?keys[slot].copy():FluidStack.EMPTY;}
    public synchronized int count(int slot){return !valid(slot)?0:quarantined[slot]!=null?quarantined[slot].getInt("Quantity"):counts[slot];}
    public synchronized long version(int slot){return valid(slot)?versions[slot]:-1;}
    public synchronized long keyVersion(int slot){return valid(slot)?keyVersions[slot]:-1;}
    public synchronized boolean quarantined(int slot){return valid(slot)&&quarantined[slot]!=null;}
    private void changed(int slot,boolean key){versions[slot]++;if(key)keyVersions[slot]++;dirty.run();}
    public synchronized long insert(int slot,FluidStack key,long amount,boolean simulate){
        if(!valid(slot)||key.isEmpty()||amount<=0||quarantined[slot]!=null)return 0;
        boolean empty=counts[slot]==0;
        if(!empty&&!FluidStack.isSameFluidSameComponents(keys[slot],key))return 0;
        if(empty&&!persistent(key))return 0;
        long accepted=Math.min(amount,(long)LIMIT-counts[slot]);
        if(!simulate&&accepted>0){if(empty)keys[slot]=key.copyWithAmount(1);counts[slot]=(int)((long)counts[slot]+accepted);changed(slot,empty);}
        return accepted;
    }
    public synchronized long extract(int slot,long amount,boolean simulate){
        if(!valid(slot)||amount<=0||quarantined[slot]!=null)return 0;
        long taken=Math.min(amount,(long)counts[slot]);
        if(!simulate&&taken>0){counts[slot]=(int)((long)counts[slot]-taken);boolean empty=counts[slot]==0;if(empty)keys[slot]=FluidStack.EMPTY;changed(slot,empty);}
        return taken;
    }
    public synchronized long insertAnywhere(FluidStack key,long amount,boolean simulate){
        if(key.isEmpty()||amount<=0)return 0;long remaining=amount;
        for(int pass=0;pass<2&&remaining>0;pass++)for(int i=0;i<SLOTS&&remaining>0;i++){
            if((counts[i]==0)!=(pass==1))continue;
            remaining-=insert(i,key,remaining,simulate);
        }
        return amount-remaining;
    }
    public synchronized long extractMatching(FluidStack key,long amount,boolean simulate){
        if(key.isEmpty()||amount<=0)return 0;long remaining=amount;
        for(int i=0;i<SLOTS&&remaining>0;i++)if(FluidStack.isSameFluidSameComponents(keys[i],key))remaining-=extract(i,remaining,simulate);
        return amount-remaining;
    }
    public synchronized CompoundTag save(HolderLookup.Provider lookup){
        var root=new CompoundTag();var list=new ListTag();
        for(int i=0;i<SLOTS;i++){
            if(quarantined[i]!=null){list.add(quarantined[i].copy());continue;}
            if(counts[i]<=0)continue;var entry=new CompoundTag();entry.putInt("Slot",i);entry.putInt("Quantity",counts[i]);entry.put("Key",keys[i].save(lookup));list.add(entry);
        }
        root.put("Slots",list);return root;
    }
    public synchronized void load(CompoundTag root,HolderLookup.Provider lookup){
        Arrays.fill(keys,FluidStack.EMPTY);Arrays.fill(counts,0);Arrays.fill(quarantined,null);
        for(var tag:root.getList("Slots",Tag.TAG_COMPOUND)){
            var e=(CompoundTag)tag;int slot=e.getInt("Slot");if(!valid(slot)||counts[slot]!=0||quarantined[slot]!=null)throw new IllegalStateException("Invalid/duplicate void-storage slot");
            int amount=e.getInt("Quantity");if(amount<=0)throw new IllegalStateException("Invalid void-storage quantity");
            try{var stack=FluidStack.parse(lookup,e.getCompound("Key")).orElseThrow();keys[slot]=stack.copyWithAmount(1);counts[slot]=amount;}
            catch(RuntimeException ex){quarantined[slot]=e.copy();} // Preserve missing mod fluids and components verbatim.
            versions[slot]++;keyVersions[slot]++;
        }
    }
}

