package dev.oriontech.neoforge.me.ae2;

import appeng.api.AECapabilities;
import appeng.api.config.Actionable;
import appeng.api.crafting.*;
import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.api.inventories.InternalInventory;
import appeng.api.networking.*;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.*;
import appeng.crafting.pattern.AEProcessingPattern;
import appeng.helpers.patternprovider.PatternContainer;
import appeng.me.helpers.MachineSource;
import dev.oriontech.neoforge.me.*;
import dev.oriontech.neoforge.me.module.MachineModule;
import dev.oriontech.neoforge.registry.ModBlocks;
import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

public final class AeMachineModule implements MeNetworkBridge,IInWorldGridNodeHost,ICraftingProvider,PatternContainer {
    private final MachineModule module;
    private final IManagedGridNode node;
    private final MachineSource source;
    private final Map<AEItemKey,Integer> slots=new HashMap<>();
    private final Set<AEItemKey> conflicts=new HashSet<>();
    private List<IPatternDetails> advertised=List.of();
    private long revision=-1;

    public AeMachineModule(MachineModule module){
        this.module=module;
        node=GridHelper.createManagedNode(this,new IGridNodeListener<AeMachineModule>(){
            public void onSaveChanges(AeMachineModule owner,IGridNode n){module.machine.setChanged();}
        }).setInWorldNode(true).setFlags(GridFlags.REQUIRE_CHANNEL).setIdlePowerUsage(1)
            .setVisualRepresentation(module.machine.getBlockState().getBlock()).addService(ICraftingProvider.class,this);
        source=new MachineSource(node::getNode);
    }
    public static void register(RegisterCapabilitiesEvent event){
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,ModBlocks.SINGLE_MACHINE_ENTITY.get(),
            (be,ctx)->be.module()!=null && be.module().network() instanceof AeMachineModule host ? host : null);
    }
    @Override public void facesChanged(){
        var exposed=EnumSet.noneOf(Direction.class);
        for(var side:Direction.values()) if(module.attached(side)) exposed.add(side);
        node.setExposedOnSides(exposed);
    }
    @Override public void create(){node.create(module.machine.getLevel(),module.machine.getBlockPos());changed();}
    @Override public void destroy(){node.destroy();}
    @Override public void save(CompoundTag tag){node.saveToNBT(tag);}
    @Override public void load(CompoundTag tag){node.loadFromNBT(tag);}
    @Override public boolean active(){return node.isActive();}
    @Override public IGridNode getGridNode(Direction side){return module.attached(side)?node.getNode():null;}
    @Override public IGrid getGrid(){return node.getGrid();}
    private IPatternDetails details(ItemStack pattern){
        try{return PatternDetailsHelper.decodePattern(pattern,module.machine.getLevel());}
        catch(RuntimeException malformed){return null;}
    }
    @Override public boolean pattern(ItemStack pattern){return decode(pattern)!=null;}
    @Override public MePatternSpec decode(ItemStack pattern){
        try{
            var spec=AeMeBridge.decodeDetails(details(pattern));
            if(spec!=null){
                dev.oriontech.neoforge.me.module.ModuleRecipePlan.amounts(spec.inputs());
                dev.oriontech.neoforge.me.module.ModuleRecipePlan.amounts(spec.outputs());
            }
            return spec;
        }catch(RuntimeException malformed){return null;}
    }
    private void rebuild(){
        long current=module.revision();
        if(current==revision)return;
        revision=current;
        slots.clear();
        var keys=new LinkedHashMap<AEItemKey,IPatternDetails>();
        conflicts.clear();
        for(int i=0;i<MachineModule.SLOTS;i++){
            var stack=module.pattern(i);
            if(stack.isEmpty()) continue;
            var key=AEItemKey.of(stack);
            Integer prior=slots.putIfAbsent(key,i);
            if(prior!=null && !module.pin(prior).equals(module.pin(i))) conflicts.add(key);
            if(module.recipe(i)!=null && details(stack) instanceof AEProcessingPattern p) keys.putIfAbsent(key,p);
        }
        conflicts.forEach(k->{slots.remove(k);keys.remove(k);});
        advertised=List.copyOf(keys.values());
    }
    @Override public void changed(){rebuild();ICraftingProvider.requestUpdate(node);}
    @Override public List<IPatternDetails> getAvailablePatterns(){rebuild();return advertised;}
    @Override public boolean conflictingBinding(ItemStack stack){rebuild();return !stack.isEmpty() && conflicts.contains(AEItemKey.of(stack));}
    @Override public boolean isBusy(){return module.busy();}
    @Override public boolean pushPattern(IPatternDetails pattern,KeyCounter[] counters){
        if(isBusy())return false;
        rebuild();
        var slot=slots.get(pattern.getDefinition());
        if(slot==null)return false;
        var incoming=new ArrayList<MeBuffer.Stack>();
        for(var counter:counters) for(var entry:counter){
            var key=AeMeBridge.key(entry.getKey());
            if(key==null || entry.getLongValue()<=0)return false;
            incoming.add(new MeBuffer.Stack(key,entry.getLongValue()));
        }
        return module.enqueue(slot,AeCraftingContext.current(),incoming);
    }
    @Override public long insert(MeKey key,long amount,boolean simulate){
        if(!active())return 0;
        return getGrid().getStorageService().getInventory().insert(AeMeBridge.key(key),amount,simulate?Actionable.SIMULATE:Actionable.MODULATE,source);
    }
    private final InternalInventory terminal=new InternalInventory(){
        public int size(){return MachineModule.SLOTS;}
        public int getSlotLimit(int slot){return 1;}
        public ItemStack getStackInSlot(int slot){return module.pattern(slot);}
        public boolean isItemValid(int slot,ItemStack stack){return !stack.isEmpty() && module.accepts(slot,stack);}
        public void setItemDirect(int slot,ItemStack stack){module.pattern(slot,stack);}
    };
    @Override public InternalInventory getTerminalPatternInventory(){return terminal;}
    @Override public boolean isVisibleInTerminal(){return active();}
    @Override public PatternContainerGroup getTerminalGroup(){
        return new PatternContainerGroup(AEItemKey.of(module.machine.getBlockState().getBlock().asItem()),module.machine.getDisplayName(),List.of());
    }
}
