package dev.oriontech.neoforge.me;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

/** Each UUID is independently persisted; the block/item only stores the access identity. */
public final class MeDeviceData extends SavedData {
    public record OwnedInput(UUID craftId,MeKey key,long amount,CompoundTag unresolved){}
    public final MeBuffer main=new MeBuffer();
    public final MeBuffer[] inputs=new MeBuffer[18];
    public final ItemStack[] patterns=new ItemStack[18];
    public final MeKey[] ghosts=new MeKey[MeBuffer.TYPES];
    public final CompoundTag[] unresolvedPatterns=new CompoundTag[18];
    public final CompoundTag[] unresolvedGhosts=new CompoundTag[MeBuffer.TYPES];
    public final long[] targets=new long[MeBuffer.TYPES];
    public final boolean[] returning=new boolean[18];
    @SuppressWarnings("unchecked") private final List<OwnedInput>[] ownedInputs=(List<OwnedInput>[])new List<?>[18];
    @SuppressWarnings("unchecked") private final Set<UUID>[] cancelPending=(Set<UUID>[])new Set<?>[18];
    public boolean absorb=true;
    public long revision;
    public long patternsRevision;
    public CompoundTag job=new CompoundTag();
    public final List<MeBuffer.Stack> extraOutputs=new ArrayList<>();
    public final ListTag unresolvedExtraOutputs=new ListTag();
    public boolean hasExtraOutputs(){return !extraOutputs.isEmpty()||!unresolvedExtraOutputs.isEmpty();}
    public MeDeviceData(){Arrays.fill(patterns,ItemStack.EMPTY);Arrays.fill(targets,1);for(int i=0;i<18;i++){inputs[i]=new MeBuffer();ownedInputs[i]=new ArrayList<>();cancelPending[i]=new HashSet<>();}}
    public void changed(){revision++;setDirty();}
    public List<OwnedInput> ownedInputs(int slot){return List.copyOf(ownedInputs[slot]);}
    public Set<UUID> ownedCrafts(){var ids=new HashSet<UUID>();for(var list:ownedInputs)for(var owner:list)if(owner.craftId()!=null&&owner.amount()>0)ids.add(owner.craftId());return ids;}
    public boolean hasOwnedInputs(UUID craft){for(var list:ownedInputs)for(var owner:list)if(craft.equals(owner.craftId())&&owner.amount()>0)return true;return false;}
    public boolean hasCancelPending(int slot){return !cancelPending[slot].isEmpty();}
    public boolean hasCancelPending(int slot,UUID craft){return cancelPending[slot].contains(craft);}
    public void setCancelPending(int slot,UUID craft,boolean pending){if(pending)cancelPending[slot].add(craft);else cancelPending[slot].remove(craft);}
    public void addOwnedInputs(int slot,UUID craft,List<MeBuffer.Stack> entries){for(var input:entries){int found=-1;for(int i=0;i<ownedInputs[slot].size();i++){var old=ownedInputs[slot].get(i);if(craft.equals(old.craftId())&&old.key()!=null&&old.key().equals(input.key())){found=i;break;}}if(found<0)ownedInputs[slot].add(new OwnedInput(craft,input.key(),input.amount(),null));else{var old=ownedInputs[slot].get(found);ownedInputs[slot].set(found,new OwnedInput(craft,old.key(),Math.addExact(old.amount(),input.amount()),null));}}}
    public long ownedAmount(int slot,UUID craft,MeKey key){long n=0;for(var owner:ownedInputs[slot])if(craft.equals(owner.craftId())&&key.equals(owner.key()))n=Math.addExact(n,owner.amount());return n;}
    public long ownedTotal(int slot,MeKey key){long n=0;for(var owner:ownedInputs[slot])if(key.equals(owner.key()))n=Math.addExact(n,owner.amount());return n;}
    public boolean extractOwned(int slot,UUID craft,MeKey key,long amount){if(amount<=0||ownedAmount(slot,craft,key)<amount||inputs[slot].count(key)<amount)return false;long removed=inputs[slot].extractKey(key,amount,false);if(removed!=amount){if(removed>0&&inputs[slot].insert(key,removed,false)!=removed)throw new IllegalStateException("Failed to roll back ME cancellation preflight");return false;}long owned=consumeOwned(slot,key,amount,craft);if(owned!=amount){if(inputs[slot].insert(key,removed,false)!=removed)throw new IllegalStateException("Failed to roll back ME ownership extraction");throw new IllegalStateException("ME input ownership changed during cancellation");}return true;}
    public void restoreOwned(int slot,UUID craft,MeKey key,long amount){if(amount<=0)return;if(inputs[slot].insert(key,amount,false)!=amount)throw new IllegalStateException("Failed to restore deferred ME inputs");addOwnedInputs(slot,craft,List.of(new MeBuffer.Stack(key,amount)));}
    public long removeOwnedAny(int slot,MeKey key,long amount){return consumeOwned(slot,key,amount,null);}
    public void indexOwned(ServerLevel level,UUID device){MeCraftingIndex.get(level).indexDevice(device,ownedCrafts());}
    /** Consume fungible material ownership in FIFO order after the matching buffer amount was removed. */
    public long consumeOwned(int slot,MeKey key,long amount,UUID onlyCraft){long left=amount;for(int i=0;i<ownedInputs[slot].size()&&left>0;){var owner=ownedInputs[slot].get(i);if(owner.key()==null||!key.equals(owner.key())||onlyCraft!=null&&!onlyCraft.equals(owner.craftId())){i++;continue;}long take=Math.min(left,owner.amount());left-=take;long remain=owner.amount()-take;if(remain==0)ownedInputs[slot].remove(i);else{ownedInputs[slot].set(i,new OwnedInput(owner.craftId(),owner.key(),remain,null));i++;}}return amount-left;}
    public static MeDeviceData get(ServerLevel level,UUID id){return level.getServer().overworld().getDataStorage().computeIfAbsent(new Factory<>(MeDeviceData::new,MeDeviceData::load,null),"orionstech_me_"+id.toString().replace("-",""));}
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries){
        var extras=unresolvedExtraOutputs.copy();for(var entry:extraOutputs){var t=entry.key().save(registries);t.putLong("amount",entry.amount());extras.add(t);}
        tag.putInt("buffer_layout",2);tag.put("extra_outputs",extras);tag.put("job",job);tag.put("main",main.save(registries));tag.putBoolean("absorb",absorb);
        var filters=new ListTag();for(int i=0;i<MeBuffer.TYPES;i++){var t=new CompoundTag();t.putInt("slot",i);t.putLong("target",targets[i]);if(unresolvedGhosts[i]!=null)t.put("ghost",unresolvedGhosts[i].copy());else if(ghosts[i]!=null)t.put("ghost",ghosts[i].save(registries));filters.add(t);}tag.put("filters",filters);
        var list=new ListTag();for(int i=0;i<18;i++){var t=new CompoundTag();t.putInt("slot",i);t.putBoolean("returning",returning[i]);if(unresolvedPatterns[i]!=null)t.put("pattern",unresolvedPatterns[i].copy());else if(!patterns[i].isEmpty())t.put("pattern",patterns[i].save(registries));if(!inputs[i].isEmpty())t.put("input",inputs[i].save(registries));var owners=new ListTag();for(var owner:ownedInputs[i]){if(owner.unresolved()!=null)owners.add(owner.unresolved().copy());else if(owner.craftId()!=null&&owner.key()!=null&&owner.amount()>0){var saved=new CompoundTag();saved.putUUID("craft",owner.craftId());saved.put("key",owner.key().save(registries));saved.putLong("amount",owner.amount());owners.add(saved);}}if(!owners.isEmpty())t.put("owned_inputs",owners);if(!cancelPending[i].isEmpty()){var pending=new ListTag();for(var craft:cancelPending[i]){var ref=new CompoundTag();ref.putUUID("craft",craft);pending.add(ref);}t.put("cancel_pending",pending);}list.add(t);}tag.put("slots",list);return tag;
    }
    private static MeDeviceData load(CompoundTag tag,HolderLookup.Provider registries){
        var data=new MeDeviceData();boolean legacy=tag.getInt("buffer_layout")<2;data.job=tag.getCompound("job").copy();
        for(var v:tag.getList("extra_outputs",Tag.TAG_COMPOUND)){var t=(CompoundTag)v;var key=MeKey.load(t,registries);if(key==null)data.unresolvedExtraOutputs.add(t.copy());else if(t.getLong("amount")>0)data.extraOutputs.add(new MeBuffer.Stack(key,t.getLong("amount")));}
        // The UUID survives hatch conversion. Restore the full saved amount before binding the live role.
        data.main.loadDeviceBuffer(tag.getList("main",Tag.TAG_COMPOUND),registries,legacy);
        data.absorb=!tag.contains("absorb")||tag.getBoolean("absorb");
        boolean hasFilters=tag.contains("filters",Tag.TAG_LIST);for(var raw:tag.getList("filters",Tag.TAG_COMPOUND)){var t=(CompoundTag)raw;int i=t.getInt("slot");if(i<0||i>=MeBuffer.TYPES)continue;data.targets[i]=Math.clamp(t.getLong("target"),0,MeBuffer.FLUID_LIMIT);if(t.contains("ghost")){data.ghosts[i]=MeKey.load(t.getCompound("ghost"),registries);if(data.ghosts[i]==null)data.unresolvedGhosts[i]=t.getCompound("ghost").copy();}}
        for(var value:tag.getList("slots",Tag.TAG_COMPOUND)){var t=(CompoundTag)value;int i=t.getInt("slot");if(i<0||i>=18)throw new IllegalArgumentException("ME slot");data.returning[i]=t.getBoolean("returning");if(!hasFilters){data.targets[i]=Math.clamp(t.getLong("target"),0,MeBuffer.FLUID_LIMIT);if(t.contains("ghost")){data.ghosts[i]=MeKey.load(t.getCompound("ghost"),registries);if(data.ghosts[i]==null)data.unresolvedGhosts[i]=t.getCompound("ghost").copy();}}data.patterns[i]=ItemStack.parseOptional(registries,t.getCompound("pattern"));if(t.contains("pattern")&&data.patterns[i].isEmpty())data.unresolvedPatterns[i]=t.getCompound("pattern").copy();data.inputs[i].load(t.getList("input",Tag.TAG_COMPOUND),registries,legacy);for(var ownerRaw:t.getList("owned_inputs",Tag.TAG_COMPOUND)){var owner=(CompoundTag)ownerRaw;if(!owner.hasUUID("craft")){data.ownedInputs[i].add(new OwnedInput(null,null,Math.max(0,owner.getLong("amount")),owner.copy()));continue;}var key=owner.contains("key")?MeKey.load(owner.getCompound("key"),registries):null;long amount=owner.getLong("amount");if(key==null||amount<=0)data.ownedInputs[i].add(new OwnedInput(owner.getUUID("craft"),null,Math.max(0,amount),owner.copy()));else data.ownedInputs[i].add(new OwnedInput(owner.getUUID("craft"),key,amount,null));}for(var pendingRaw:t.getList("cancel_pending",Tag.TAG_COMPOUND)){var pending=(CompoundTag)pendingRaw;if(pending.hasUUID("craft"))data.cancelPending[i].add(pending.getUUID("craft"));}}
        return data;
    }
}
