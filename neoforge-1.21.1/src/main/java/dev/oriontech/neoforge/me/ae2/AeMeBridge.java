package dev.oriontech.neoforge.me.ae2;

import appeng.api.AECapabilities;
import appeng.api.config.Actionable;
import appeng.api.crafting.*;
import appeng.api.networking.*;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.pathing.ChannelMode;
import appeng.api.networking.ticking.*;
import appeng.api.stacks.*;
import appeng.api.storage.StorageHelper;
import appeng.api.inventories.InternalInventory;
import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.crafting.pattern.AEProcessingPattern;
import appeng.helpers.patternprovider.PatternContainer;
import appeng.me.helpers.MachineSource;
import dev.oriontech.neoforge.me.*;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import java.util.*;

/** Only this package links AE2 classes. The grid owner also exposes the native pattern-terminal contract. */
public final class AeMeBridge implements MeNetworkBridge,IInWorldGridNodeHost,ICraftingProvider,IGridTickable,PatternContainer {
    private final MeDeviceEntity be;
    private final IManagedGridNode node;
    private final MachineSource source;
    private long announced=-1;
    private final Map<AEItemKey,Integer> slots=new HashMap<>();
    private final List<IPatternDetails> patterns=new ArrayList<>();
    public AeMeBridge(MeDeviceEntity be){this.be=be;node=GridHelper.createManagedNode(this,new IGridNodeListener<AeMeBridge>(){
        public void onSaveChanges(AeMeBridge owner,IGridNode node){be.setChanged();}
        @Override public void onStateChanged(AeMeBridge owner,IGridNode node,State state){owner.changed();}
    }).setInWorldNode(true).setFlags(GridFlags.REQUIRE_CHANNEL).setIdlePowerUsage(1).setVisualRepresentation(be.getBlockState().getBlock())
      .addService(IGridTickable.class,this).addService(ICraftingProvider.class,this);
        source=new MachineSource(node::getNode);
    }
    public static void register(RegisterCapabilitiesEvent event){AeMachineModule.register(event);event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,MeHatches.ENTITY.get(),(be,side)->be.network() instanceof AeMeBridge bridge?bridge:null);}
    @Override public void create(){node.create(be.getLevel(),be.getBlockPos());changed();}
    @Override public void destroy(){node.destroy();}
    @Override public void load(CompoundTag tag){node.loadFromNBT(tag);}
    @Override public void save(CompoundTag tag){node.saveToNBT(tag);}
    @Override public boolean active(){return node.isActive();}
    @Override public IGridNode getGridNode(Direction dir){return node.getNode();}
    @Override public IGrid getGrid(){return node.getGrid();}
    public IManagedGridNode managedNode(){return node;}
    public MeDeviceEntity device(){return be;}
    @Override public MeNetworkBridge.Status status(){var gridNode=node.getNode();if(gridNode==null)return new MeNetworkBridge.Status(false,false,false,0,0);int max=gridNode.getMaxChannels();var grid=gridNode.getGrid();if(grid!=null&&grid.getPathingService().getChannelMode()==ChannelMode.INFINITE)max=-1;return new MeNetworkBridge.Status(gridNode.isPowered(),gridNode.hasGridBooted(),gridNode.meetsChannelRequirements(),gridNode.getUsedChannels(),max);}
    public static AEKey key(MeKey key){return key==null?null:key.isFluid()?AEFluidKey.of(key.fluid()):AEItemKey.of(key.item());}
    public static MeKey key(AEKey key){return key instanceof AEItemKey item?MeKey.of(item.toStack()):key instanceof AEFluidKey fluid?MeKey.of(fluid.toStack(1)):null;}
    private IPatternDetails details(ItemStack stack){try{return PatternDetailsHelper.decodePattern(stack,be.getLevel());}catch(RuntimeException malformed){return null;}}
    @Override public boolean pattern(ItemStack stack){return details(stack) instanceof AEProcessingPattern;}
    @Override public MePatternSpec decode(ItemStack stack){return decodeDetails(details(stack));}
    static MePatternSpec decodeDetails(IPatternDetails details){if(!(details instanceof AEProcessingPattern))return null;var inputs=new ArrayList<MeBuffer.Stack>();for(var input:details.getInputs()){var first=input.getPossibleInputs()[0];var key=key(first.what());if(key==null)return null;inputs.add(new MeBuffer.Stack(key,Math.multiplyExact(first.amount(),input.getMultiplier())));}var outputs=new ArrayList<MeBuffer.Stack>();for(var out:details.getOutputs()){var key=key(out.what());if(key==null)return null;outputs.add(new MeBuffer.Stack(key,out.amount()));}return new MePatternSpec(inputs,outputs);}
    private void rebuild(){var d=be.data();if(d==null||announced==d.patternsRevision)return;announced=d.patternsRevision;patterns.clear();slots.clear();if(be.kind()==MeHatches.Kind.PATTERN)for(int i=0;i<18;i++){var details=details(d.patterns[i]);if(!d.returning[i]&&!d.hasCancelPending(i)&&details instanceof AEProcessingPattern&&decode(d.patterns[i])!=null){patterns.add(details);slots.put(details.getDefinition(),i);}}ICraftingProvider.requestUpdate(node);}
    @Override public void changed(){rebuild();node.ifPresent((grid,n)->grid.getTickManager().alertDevice(n));}
    @Override public void rebound(){announced=-1;changed();}
    @Override public List<IPatternDetails> getAvailablePatterns(){rebuild();return List.copyOf(patterns);}
    @Override public boolean isBusy(){return !node.isActive()||be.controller()==null||be.data()!=null&&!be.data().job.isEmpty()&&!MeMultiblocks.ownsDeviceJob(be.controller(),be);}
    @Override public boolean pushPattern(IPatternDetails pattern,KeyCounter[] inputHolder){
        if(isBusy()||be.data()==null||be.data().hasExtraOutputs())return false;rebuild();var slot=slots.get(pattern.getDefinition());if(slot==null||be.data().returning[slot]||be.data().hasCancelPending(slot))return false;var craft= AeCraftingContext.current();if(craft==null)return false;var spec=be.spec(slot);if(spec==null||!MeMultiblocks.canProcess(be,spec))return false;
        var incoming=new ArrayList<MeBuffer.Stack>();for(var counter:inputHolder)for(var entry:counter){var key=key(entry.getKey());if(key==null||entry.getLongValue()<=0)return false;incoming.add(new MeBuffer.Stack(key,entry.getLongValue()));}
        if(!be.data().inputs[slot].acceptPattern(incoming,false)||!sameResources(incoming,spec.inputs()))return false;
        // AE2 retains ownership on false. On true all counters are transferred as one checked transaction.
        if(!be.data().inputs[slot].acceptPattern(incoming,true))throw new IllegalStateException("ME pattern admission changed on server thread");be.data().addOwnedInputs(slot,craft,incoming);if(be.getLevel() instanceof net.minecraft.server.level.ServerLevel level)MeCraftingIndex.get(level).refresh(craft,be.id(),true);be.changed();return true;
    }
    private static boolean sameResources(List<MeBuffer.Stack> a,List<MeBuffer.Stack> b){var aa=new HashMap<MeKey,Long>();var bb=new HashMap<MeKey,Long>();for(var s:a)aa.merge(s.key(),s.amount(),Math::addExact);for(var s:b)bb.merge(s.key(),s.amount(),Math::addExact);return aa.equals(bb);}
    @Override public TickingRequest getTickingRequest(IGridNode n){return new TickingRequest(5,80,false);}
    @Override public TickRateModulation tickingRequest(IGridNode n,int elapsed){if(!active()||be.data()==null)return TickRateModulation.IDLE;boolean moved=false,retrySoon=false;var data=be.data();
        if(be.kind().input())for(int i=0;i<MeBuffer.TYPES;i++){int slot=be.kind().fluid()?i+MeBuffer.TYPES:i;var actual=data.main.key(slot);var desired=data.ghosts[i];long count=data.main.amount(slot);
            if(actual!=null&&(!actual.equals(desired)||count>data.targets[i])){long excess=actual.equals(desired)?count-data.targets[i]:count;long sent=insert(actual,excess,false);if(sent>0){data.main.extract(slot,sent,false);moved=true;}else retrySoon=true;continue;}
            if(desired!=null&&count<data.targets[i]){long needed=data.targets[i]-count;long capacity=data.main.insert(slot,desired,needed,true);long received=StorageHelper.poweredExtraction(getGrid().getEnergyService(),getGrid().getStorageService().getInventory(),key(desired),capacity,source);if(received>0){data.main.insert(slot,desired,received,false);moved=true;}if(received<needed)retrySoon=true;}
        }else {moved=flush(data.main);for(int i=0;i<18;i++)if(data.returning[i]){var before=data.inputs[i].entries();boolean sentAny=flush(data.inputs[i]);moved|=sentAny;for(var entry:before){long sent=entry.amount()-data.inputs[i].count(entry.key());if(sent>0)data.removeOwnedAny(i,entry.key(),sent);}if(data.inputs[i].isEmpty()){data.returning[i]=false;data.patternsRevision++;moved=true;}if(be.getLevel() instanceof net.minecraft.server.level.ServerLevel level)data.indexOwned(level,be.id());}var iterator=data.extraOutputs.listIterator();while(iterator.hasNext()){var extra=iterator.next();long sent=insert(extra.key(),extra.amount(),false);if(sent>0){moved=true;if(sent==extra.amount())iterator.remove();else iterator.set(new MeBuffer.Stack(extra.key(),extra.amount()-sent));}}}
        if(moved){be.changed();return TickRateModulation.FASTER;}if(retrySoon)return TickRateModulation.FASTER;return TickRateModulation.SLOWER;
    }
    @Override public long insert(MeKey key,long amount,boolean simulate){if(amount<=0||!active())return 0;return getGrid().getStorageService().getInventory().insert(key(key),amount,simulate?Actionable.SIMULATE:Actionable.MODULATE,source);}
    private boolean flush(MeBuffer buffer){boolean moved=false;for(int i=0;i<MeBuffer.SIZE;i++)if(buffer.key(i)!=null){long sent=insert(buffer.key(i),buffer.amount(i),false);if(sent>0){buffer.extract(i,sent,false);moved=true;}}return moved;}
    @Override public boolean returnUnused(MeBuffer buffer){if(buffer.isEmpty())return true;if(!active())return false;if(flush(buffer))be.changed();return buffer.isEmpty();}
    private final InternalInventory terminal=new InternalInventory(){
        public int size(){return 18;}
        public int getSlotLimit(int slot){return 1;}
        public ItemStack getStackInSlot(int slot){return be.data()==null?ItemStack.EMPTY:be.data().patterns[slot].copy();}
        public boolean isItemValid(int slot,ItemStack stack){return !stack.isEmpty()&&be.replacePattern(slot,stack,false);}
        public void setItemDirect(int slot,ItemStack stack){if(!be.replacePattern(slot,stack,true))throw new IllegalStateException("Pattern replacement rejected: materials are awaiting return");}
        @Override public ItemStack extractItem(int slot,int amount,boolean simulate){var item=getStackInSlot(slot);if(amount<1||item.isEmpty())return ItemStack.EMPTY;if(!be.replacePattern(slot,ItemStack.EMPTY,!simulate))return ItemStack.EMPTY;return item;}
    };
    @Override public boolean isVisibleInTerminal(){return be.kind()==MeHatches.Kind.PATTERN&&active();}
    @Override public InternalInventory getTerminalPatternInventory(){return terminal;}
    @Override public PatternContainerGroup getTerminalGroup(){return new PatternContainerGroup(AEItemKey.of(be.getBlockState().getBlock().asItem()),be.getDisplayName(),List.of());}
}
