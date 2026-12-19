package dev.oriontech.neoforge.me;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;

/** Thirty-six item and thirty-six fluid types, with bounded long arithmetic for every operation. */
public final class MeBuffer {
    public static final int TYPES=36,ITEM_LIMIT=4096,FLUID_LIMIT=64000,SIZE=TYPES*2;
    private int fluidLimit = FLUID_LIMIT;
    private final MeKey[] keys=new MeKey[SIZE];
    private final long[] amounts=new long[SIZE];
    private final CompoundTag[] unresolved=new CompoundTag[SIZE];
    public record Stack(MeKey key,long amount){public Stack{Objects.requireNonNull(key);if(amount<=0)throw new IllegalArgumentException("amount");}}
    public MeKey key(int slot){return keys[slot];}
    public long amount(int slot){return amounts[slot];}
    public boolean unresolved(int slot){return unresolved[slot]!=null;}
    void bind(MeHatches.Kind kind) {
        fluidLimit = kind.fluidCapacity();
    }
    public int limit(int slot){return slot<TYPES?ITEM_LIMIT:fluidLimit;}
    public boolean isEmpty(){for(long n:amounts)if(n!=0)return false;return true;}
    public void set(int slot,MeKey key,long n){if(slot<0||slot>=SIZE||n<0||n>limit(slot)||n>0&&(key==null||key.isFluid()!=(slot>=TYPES)))throw new IllegalArgumentException("Invalid ME buffer entry");keys[slot]=n==0?null:key;amounts[slot]=n;unresolved[slot]=null;}
    public long insert(int slot,MeKey key,long offered,boolean simulate){if(unresolved[slot]!=null||key==null||offered<=0||key.isFluid()!=(slot>=TYPES)||keys[slot]!=null&&!keys[slot].equals(key))return 0;long n=Math.min(offered,Math.max(0,limit(slot)-amounts[slot]));if(!simulate&&n>0)set(slot,key,amounts[slot]+n);return n;}
    public long extract(int slot, long wanted, boolean simulate) {
        if (keys[slot] == null) return 0;
        long n = Math.min(Math.max(0, wanted), amounts[slot]);
        // A wrench conversion can leave more than the new input limit. Allow draining the excess.
        if (!simulate && n > 0) {
            amounts[slot] -= n;
            if (amounts[slot] == 0) keys[slot] = null;
        }
        return n;
    }
    public long extractKey(MeKey key,long wanted,boolean simulate){if(key==null||wanted<=0)return 0;long left=wanted;int from=key.isFluid()?TYPES:0,to=from+TYPES;for(int i=from;i<to&&left>0;i++)if(key.equals(keys[i]))left-=extract(i,left,simulate);return wanted-left;}
    public long insert(MeKey key, long wanted, boolean simulate) {
        if (key == null || wanted <= 0) return 0;
        int first = key.isFluid() ? TYPES : 0;
        long left = wanted;
        // Existing stacks first, then empty slots. Each slot contributes room only once.
        for (int slot = first; slot < first + TYPES && left > 0; slot++) {
            if (keys[slot] != null) left -= insert(slot, key, left, simulate);
        }
        for (int slot = first; slot < first + TYPES && left > 0; slot++) {
            if (keys[slot] == null) left -= insert(slot, key, left, simulate);
        }
        return wanted - left;
    }

    public long count(MeKey key) {
        int first = key.isFluid() ? TYPES : 0;
        long total = 0;
        for (int slot = first; slot < first + TYPES; slot++) {
            if (key.equals(keys[slot])) total += amounts[slot];
        }
        return total;
    }
    public boolean consume(List<Stack> requested,boolean execute){var next=copy();for(var entry:requested){long left=entry.amount;for(int i=0;i<SIZE&&left>0;i++)if(entry.key.equals(next.keys[i]))left-=next.extract(i,left,false);if(left>0)return false;}if(execute)replace(next);return true;}
    public boolean acceptAll(List<Stack> offered,boolean execute){var next=copy();for(var entry:offered)if(next.insert(entry.key,entry.amount,false)!=entry.amount)return false;if(execute)replace(next);return true;}
    public boolean acceptPattern(List<Stack> offered,boolean execute){var added=new HashMap<MeKey,Long>();for(var entry:offered){long limit=entry.key.isFluid()?FLUID_LIMIT:ITEM_LIMIT;if(entry.amount>limit)return false;long sum=added.getOrDefault(entry.key,0L)+entry.amount;if(sum>limit-count(entry.key))return false;added.put(entry.key,sum);}return acceptAll(offered,execute);}
    public MeBuffer copy(){var b=new MeBuffer();b.fluidLimit=fluidLimit;b.replace(this);return b;}
    public void replace(MeBuffer b){System.arraycopy(b.keys,0,keys,0,SIZE);System.arraycopy(b.amounts,0,amounts,0,SIZE);System.arraycopy(b.unresolved,0,unresolved,0,SIZE);}
    public List<Stack> entries(){var out=new ArrayList<Stack>();for(int i=0;i<SIZE;i++)if(keys[i]!=null)out.add(new Stack(keys[i],amounts[i]));return out;}
    public ListTag save(HolderLookup.Provider registries){var list=new ListTag();for(int i=0;i<SIZE;i++)if(unresolved[i]!=null)list.add(unresolved[i].copy());else if(keys[i]!=null){var tag=keys[i].save(registries);tag.putInt("slot",i);tag.putLong("amount",amounts[i]);list.add(tag);}return list;}
    public void load(ListTag list,HolderLookup.Provider registries){load(list,registries,false);}
    void loadDeviceBuffer(ListTag list, HolderLookup.Provider registries, boolean legacy) {
        int previous = fluidLimit;
        try {
            fluidLimit = MeHatches.Kind.FLUID_OUTPUT.fluidCapacity();
            load(list, registries, legacy);
        } finally {
            fluidLimit = previous;
        }
    }
    /** Old buffers stored eighteen item types followed by eighteen fluid types. */
    public void load(ListTag list,HolderLookup.Provider registries,boolean legacyEighteenTypes){Arrays.fill(keys,null);Arrays.fill(amounts,0);Arrays.fill(unresolved,null);for(var value:list){var tag=(CompoundTag)value;int savedSlot=tag.getInt("slot");int slot=legacyEighteenTypes&&savedSlot>=18?savedSlot+18:savedSlot;if(savedSlot<0||slot<0||slot>=SIZE||tag.getLong("amount")<0||tag.getLong("amount")>limit(slot))throw new IllegalArgumentException("Invalid saved ME quantity");var relocated=tag.copy();relocated.putInt("slot",slot);var key=MeKey.load(tag,registries);if(key==null&&tag.getLong("amount")>0){unresolved[slot]=relocated;amounts[slot]=tag.getLong("amount");}else set(slot,key,tag.getLong("amount"));}}
}
