package dev.oriontech.neoforge.me.module;

import dev.oriontech.neoforge.block.SingleMachineBlock;
import dev.oriontech.neoforge.filter.RecipeFilterEpoch;
import dev.oriontech.neoforge.machine.*;
import dev.oriontech.neoforge.me.*;
import dev.oriontech.neoforge.me.MeBuffer.Stack;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

/** Lives only on an equipped machine. The CPU delivery and finished returns never enter exposed handlers. */
public final class MachineModule {
    public static final int SLOTS = 36;
    public final SingleMachineBlockEntity machine;
    private final ItemStack[] patterns = new ItemStack[SLOTS];
    private final CompoundTag[] unresolved = new CompoundTag[SLOTS];
    private final String[] pins = new String[SLOTS];
    private final ProcessingRecipe[] bound = new ProcessingRecipe[SLOTS];
    private final boolean[] ambiguous = new boolean[SLOTS];
    private int localFaces, epoch=-1, tier=-1;
    private boolean dirty=true;
    private long revision;
    private CompoundTag nodeData = new CompoundTag();
    private MeNetworkBridge network = MeNetworkBridge.NONE;
    private UUID craft, ticket;
    private ModuleLedger ledger;
    private ModuleLedger ledger(){
        if(ledger==null)ledger=ModuleLedger.get((ServerLevel)machine.getLevel());
        return ledger;
    }
    private String requested="";
    private List<Stack> incoming=List.of(), wanted=List.of(), installed=List.of(), retained=List.of();
    private final List<Stack> returns=new ArrayList<>();
    private boolean working;
    private List<Stack> committed=List.of();
    private CompoundTag unavailable;
    private CompoundTag unreadableOutputs;
    private boolean refundOnLoad;
    private int startDelay;
    private int retry, delay=1;

    public MachineModule(SingleMachineBlockEntity machine) {
        this.machine=machine;
        Arrays.fill(patterns,ItemStack.EMPTY);
        Arrays.fill(pins,"");
    }

    public MeNetworkBridge network(){ return network; }
    public boolean working(){ return working; }
    public boolean queued(){ return ticket!=null; }
    public boolean returning(){ return !returns.isEmpty(); }
    public long revision(){ refresh(); return revision; }
    public boolean busy(){ return queued() || returning() || !network.active(); }
    public int localFaces(){ return localFaces; }
    public void localFaces(int mask){ localFaces=mask & 63 & ~(1<<Direction.NORTH.ordinal()); }
    public int count(){ return Integer.bitCount(localFaces); }
    private Direction local(Direction side){
        if(!side.getAxis().isHorizontal()) return side;
        var facing=machine.getBlockState().getValue(SingleMachineBlock.FACING);
        for(var direction=Direction.NORTH;direction!=facing;direction=direction.getClockWise()) side=side.getCounterClockWise();
        return side;
    }
    public boolean attached(Direction side){
        return side!=null && (localFaces & (1<<local(side).ordinal()))!=0;
    }
    public void toggle(Direction side){
        var face=local(side);
        if(face==Direction.NORTH)return;
        localFaces ^= 1<<face.ordinal();
        facesChanged();
    }
    public void facesChanged(){
        network.facesChanged();
        machine.setChanged();
        if(machine.getLevel() instanceof ServerLevel level) {
            level.invalidateCapabilities(machine.getBlockPos());
            var state=machine.getBlockState();
            level.sendBlockUpdated(machine.getBlockPos(),state,state,3);
        }
    }
    public void openNetwork(){
        if(refundOnLoad && unavailable==null && machine.getLevel() instanceof ServerLevel){refundOnLoad=false;dismantle();}
        if(unavailable==null && network==MeNetworkBridge.NONE && machine.getLevel() instanceof ServerLevel && ModList.get().isLoaded("ae2")){
            network=new dev.oriontech.neoforge.me.ae2.AeMachineModule(this);
            network.load(nodeData);
            network.facesChanged();
            network.create();
            machine.getLevel().invalidateCapabilities(machine.getBlockPos());
        }
    }
    public void closeNetwork(){
        network.save(nodeData);
        network.destroy();
        network=MeNetworkBridge.NONE;
        dirty=true;
    }
    public boolean removable(){
        if(unavailable!=null || working || queued() || returning()) return false;
        for(int i=0;i<SLOTS;i++) if(!patterns[i].isEmpty() || unresolved[i]!=null) return false;
        return true;
    }
    public ItemStack pattern(int i){return unavailable==null?patterns[i].copy():ItemStack.EMPTY;}
    public boolean editable(int i){return unavailable==null && i>=0 && i<SLOTS && unresolved[i]==null;}
    public boolean accepts(int i,ItemStack stack){return editable(i) && (stack.isEmpty() || network.pattern(stack) && dev.oriontech.neoforge.voidstorage.StorageWireSafety.roundtrip(stack,machine.getLevel().registryAccess()));}
    public void pattern(int i,ItemStack stack){
        if(!accepts(i,stack) || ItemStack.matches(patterns[i],stack)) return;
        patterns[i]=stack.isEmpty()?ItemStack.EMPTY:stack.copyWithCount(1);
        pins[i]="";
        invalidate();
    }
    private void invalidate(){
        dirty=true;
        machine.setChanged();
        network.changed();
    }
    public ProcessingRecipe recipe(int i){ refresh(); return bound[i]; }
    public String pin(int i){return pins[i];}
    public boolean ambiguous(int i){ refresh(); return ambiguous[i]; }
    private String signature(ProcessingRecipe r){
        return ModuleRecipes.of(machine).signature(r,machine.getLevel().registryAccess());
    }
    private void refresh(){
        if(!(machine.getLevel() instanceof ServerLevel) || network==MeNetworkBridge.NONE) return;
        if(!dirty && tier==machine.selectedTier() && epoch==RecipeFilterEpoch.datapackGeneration) return;
        dirty=false; tier=machine.selectedTier(); epoch=RecipeFilterEpoch.datapackGeneration;
        for(int i=0;i<SLOTS;i++){
            bound[i]=null;
            var spec=patterns[i].isEmpty()?null:network.decode(patterns[i]);
            var candidates=spec==null?List.<ProcessingRecipe>of():ModuleRecipes.of(machine).candidates(machine,spec);
            if(candidates.size()==1 && pins[i].isEmpty()){
                pins[i]=signature(candidates.getFirst());
                machine.setChanged();
            }
            for(var r:candidates) if(pins[i].equals(signature(r))){bound[i]=r;break;}
            ambiguous[i]=bound[i]==null && candidates.size()>1;
        }
        revision++;
    }
    public boolean enqueue(int slot,UUID owner,List<Stack> delivery){
        if(owner==null || busy()) return false;
        var r=recipe(slot);
        var spec=network.decode(patterns[slot]);
        if(r==null || spec==null || !ModuleRecipePlan.amounts(delivery).equals(ModuleRecipePlan.amounts(spec.inputs()))
                || ModuleRecipePlan.allocate(r,delivery,machine)==null || dustBlocked(r)) return false;
        craft=owner;
        ticket=UUID.randomUUID();
        requested=pins[slot];
        incoming=List.copyOf(delivery);
        wanted=spec.outputs();
        cachedSignature="";
        startDelay=0;
        ledger().add(craft,ticket);
        machine.setChanged();
        return true;
    }
    private boolean dustBlocked(ProcessingRecipe recipe){
        if(machine.kind()!=MachineKind.EXTRACTOR || !recipe.id().endsWith("/dust")) return false;
        DustMeltingRules.refreshServer();
        return DustMeltingRules.blocks(recipe.itemsIn().getFirst(),false);
    }
    private void clearQueue(){
        ledger().close(craft,ticket);
        craft=null;ticket=null;requested="";incoming=List.of();wanted=List.of();
        machine.setChanged();
    }
    private ProcessingRecipe queuedRecipe;
    private int queueEpoch=-1, queueTier=-1;
    private String cachedSignature="";
    public ProcessingRecipe start(){
        if(!queued() || working || returning() || !network.active()) return null;
        if(queueEpoch!=RecipeFilterEpoch.datapackGeneration || queueTier!=machine.selectedTier() || !cachedSignature.equals(requested)){
            queueEpoch=RecipeFilterEpoch.datapackGeneration;queueTier=machine.selectedTier();cachedSignature=requested;
            queuedRecipe=null;
            for(var r:ModuleRecipes.of(machine).candidates(machine,new MePatternSpec(incoming,wanted)))
                if(signature(r).equals(requested)){queuedRecipe=r;break;}
        }
        if(queuedRecipe==null || startDelay-->0) return null;
        var plan=ModuleRecipePlan.allocate(queuedRecipe,incoming,machine);
        if(plan==null || dustBlocked(queuedRecipe)){startDelay=19;return null;}
        committed=incoming;
        retained=plan.retained();installed=plan.installed();
        working=true;
        clearQueue();
        return queuedRecipe;
    }
    /** Keep the original output NBT if a registry entry temporarily disappears during an active batch. */
    public void checkSavedOutput(CompoundTag batch,String key,int decoded){
        if(working && batch.getList(key,Tag.TAG_COMPOUND).size()!=decoded){
            if(unreadableOutputs==null)unreadableOutputs=new CompoundTag();
            unreadableOutputs.put(key,batch.getList(key,Tag.TAG_COMPOUND).copy());
        }
    }
    public void preserveSavedOutputs(CompoundTag batch){
        if(unreadableOutputs!=null)batch.merge(unreadableOutputs);
    }
    public boolean catalystsReady(){
        if(unavailable!=null || unreadableOutputs!=null) return false;
        if(installed.isEmpty()) return true;
        for(var reserved:installed){
            long found=0;
            if(reserved.key().isFluid()){
                for(int i=0;i<machine.kind().fluidInputs();i++){
                    var stack=machine.fluids().tank(i).getFluid();
                    if(reserved.key().matches(stack)) found+=stack.getAmount();
                }
            }else{
                int mold=machine.kind().moldSlot();
                for(int i=0;i<machine.kind().itemInputs();i++){
                    if(mold>=0 && mold!=i)continue;
                    var stack=machine.getItem(i);
                    if(reserved.key().matches(stack))found+=stack.getCount();
                }
            }
            if(found<reserved.amount())return false;
        }
        return true;
    }
    public void finish(List<Stack> results){
        returns.addAll(results);
        returns.addAll(retained);
        installed=List.of();retained=List.of();committed=List.of();working=false;
        retry=0;delay=1;
        machine.setChanged();
    }
    /** On physical removal restore each original CPU key exactly once. Installed catalysts remain in the machine. */
    public void dismantle(){
        if(unavailable!=null){
            unavailable.putBoolean("refundOnRestore",true);
            return;
        }
        if(queued()){
            returns.addAll(incoming);
            clearQueue();
        }
        if(working){
            returns.addAll(committed);
            committed=List.of();retained=List.of();installed=List.of();working=false;
            unreadableOutputs=null;
        }
        machine.setChanged();
    }
    public void tick(){
        if(unavailable!=null || network==MeNetworkBridge.NONE)return;
        if(epoch!=RecipeFilterEpoch.datapackGeneration || tier!=machine.selectedTier()) network.changed();
        if(queued() && ledger().canceled(ticket)){
            returns.addAll(incoming);
            clearQueue();
        }
        if(returns.isEmpty() || !network.active() || retry-->0) return;
        boolean moved=false;
        for(var it=returns.listIterator();it.hasNext();){
            var stack=it.next();
            long sent=network.insert(stack.key(),stack.amount(),false);
            if(sent<=0) continue;
            if(sent>=stack.amount()) it.remove(); else it.set(new Stack(stack.key(),stack.amount()-sent));
            moved=true;
            machine.setChanged();
        }
        delay=moved?1:Math.min(80,delay*2);
        retry=delay-1;
    }
    private static ListTag writeStacks(List<Stack> stacks,HolderLookup.Provider reg){
        var list=new ListTag();
        for(var stack:stacks){var t=stack.key().save(reg);t.putLong("amount",stack.amount());list.add(t);}
        return list;
    }
    private static List<Stack> readStacks(CompoundTag tag,String name,HolderLookup.Provider reg){
        var result=new ArrayList<Stack>();
        for(var value:tag.getList(name,Tag.TAG_COMPOUND)){
            var t=(CompoundTag)value;
            result.add(new Stack(Objects.requireNonNull(MeKey.load(t,reg),"Missing ME module resource in "+name),t.getLong("amount")));
        }
        return List.copyOf(result);
    }
    public CompoundTag save(HolderLookup.Provider reg){
        if(unavailable!=null){var raw=unavailable.copy();raw.putInt("faces",localFaces);return raw;}
        var tag=new CompoundTag();
        tag.putInt("faces",localFaces);
        network.save(nodeData);tag.put("node",nodeData.copy());
        var slots=new ListTag();
        for(int i=0;i<SLOTS;i++) if(!patterns[i].isEmpty() || unresolved[i]!=null){
            var t=new CompoundTag();t.putInt("slot",i);t.put("item",unresolved[i]!=null?unresolved[i].copy():patterns[i].save(reg));
            t.putString("pin",pins[i]);slots.add(t);
        }
        tag.put("patterns",slots);
        if(queued()){
            tag.putUUID("craft",craft);tag.putUUID("ticket",ticket);tag.putString("requested",requested);
            tag.put("incoming",writeStacks(incoming,reg));tag.put("wanted",writeStacks(wanted,reg));
        }
        if(refundOnLoad)tag.putBoolean("refundOnRestore",true);
        tag.putBoolean("working",working);
        tag.put("committed",writeStacks(committed,reg));
        tag.put("installed",writeStacks(installed,reg));tag.put("retained",writeStacks(retained,reg));tag.put("returns",writeStacks(returns,reg));
        return tag;
    }
    public void load(CompoundTag tag,HolderLookup.Provider reg){
        localFaces(tag.getInt("faces"));nodeData=tag.getCompound("node").copy();
        for(var value:tag.getList("patterns",Tag.TAG_COMPOUND)){
            var t=(CompoundTag)value;
            int i=t.getInt("slot");
            patterns[i]=ItemStack.parseOptional(reg,t.getCompound("item"));
            if(patterns[i].isEmpty()) unresolved[i]=t.getCompound("item").copy();
            pins[i]=t.getString("pin");
        }
        working=tag.getBoolean("working");
        refundOnLoad=tag.getBoolean("refundOnRestore");
        try {
            if(tag.hasUUID("ticket")){
                craft=tag.getUUID("craft");ticket=tag.getUUID("ticket");requested=tag.getString("requested");
                incoming=readStacks(tag,"incoming",reg);wanted=readStacks(tag,"wanted",reg);
            }
            committed=readStacks(tag,"committed",reg);
            installed=readStacks(tag,"installed",reg);retained=readStacks(tag,"retained",reg);
            returns.addAll(readStacks(tag,"returns",reg));
        } catch(IllegalArgumentException | NullPointerException missingResource){
            unavailable=tag.copy();
            if(refundOnLoad)working=false;
        }
    }
}
