package dev.oriontech.neoforge.machine;

import dev.oriontech.neoforge.me.module.MachineModule;
import dev.oriontech.neoforge.redstone.Control;
import dev.oriontech.neoforge.redstone.ControlFaces;
import dev.oriontech.neoforge.redstone.ControlSensors;
import dev.oriontech.neoforge.me.MeBuffer;
import dev.oriontech.neoforge.me.MeKey;
import dev.gridengineering.energy.CurrentLimitedPowerSink;
import dev.gridengineering.energy.InternalPowerEndpoint;
import dev.gridengineering.energy.VoltageAwarePowerSink;
import dev.gridengineering.energy.VoltageLimitedPowerSink;
import dev.oriontech.neoforge.registry.ModBlocks;
import dev.oriontech.neoforge.registry.ModMenus;
import dev.oriontech.neoforge.block.SingleMachineBlock;
import dev.oriontech.neoforge.menu.SingleMachineMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.ContainerHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

/** 단일 기계 공통 인벤토리, FE 저장소, 레시피 처리기, Grid endpoint. */
public final class SingleMachineBlockEntity extends BaseContainerBlockEntity
        implements InternalPowerEndpoint, VoltageAwarePowerSink, VoltageLimitedPowerSink, CurrentLimitedPowerSink, dev.oriontech.neoforge.redstone.ControlHost, ControlSensors.Source {
    private static final String ENERGY_TAG = "Energy";
    private static final String PROGRESS_TAG = "Progress";
    private static final String SELECTED_TIER_TAG = "SelectedTier";
    private static final String PROCESSING_OUTPUT_TAG = "ProcessingOutput";
    private final MachineKind kind;
    @Nullable private final RockGenerator rockGenerator;
    private final PowerTier physicalTier;
    private final NonNullList<ItemStack> items;
    private final MachineFluidStorage fluids;
    @Nullable private java.util.List<FluidStack> legacyMixerInputs;
    private final net.neoforged.neoforge.items.IItemHandler itemHandler;
    private java.util.List<ItemStack> pendingItems = java.util.List.of();
    private java.util.List<net.neoforged.neoforge.fluids.FluidStack> pendingFluids = java.util.List.of();
    private java.util.List<net.neoforged.neoforge.fluids.FluidStack> optionalFluids=java.util.List.of();
    private java.util.List<ProcessingRecipe.ChanceOutput> pendingChance=java.util.List.of();
    private int searchEpoch=-1,lastSearchHash,failedSearchStatus;
    private boolean failedSearch;
    private java.util.List<ItemStack> failedItems=java.util.List.of();
    private java.util.List<net.neoforged.neoforge.fluids.FluidStack> failedFluids=java.util.List.of();
    private java.util.List<dev.oriontech.neoforge.filter.SlotRule> failedRules=java.util.List.of();
    private java.util.List<dev.oriontech.neoforge.filter.FluidSlotRule> failedFluidRules=java.util.List.of();
    private boolean sameFailedSearch(){
        for(int i=0;i<fluids.getTanks();i++)if(i>=failedFluidRules.size()||!dev.oriontech.neoforge.filter.FluidFilters.get(this,i).equals(failedFluidRules.get(i)))return false;
        if(failedItems.size()!=items.size()||failedFluids.size()!=fluids.getTanks())return false;
        for(int i=0;i<items.size();i++)if(!ItemStack.matches(items.get(i),failedItems.get(i))||!dev.oriontech.neoforge.filter.SlotFilters.get(this,i).equals(failedRules.get(i)))return false;
        for(int i=0;i<failedFluids.size();i++){var a=failedFluids.get(i);var b=fluids.tank(i).getFluid();if(a.getAmount()!=b.getAmount()||!net.neoforged.neoforge.fluids.FluidStack.isSameFluidSameComponents(a,b))return false;}
        return true;
    }
    private void rememberFailedSearch(){
        var fluidRules=new java.util.ArrayList<dev.oriontech.neoforge.filter.FluidSlotRule>();for(int i=0;i<fluids.getTanks();i++)fluidRules.add(dev.oriontech.neoforge.filter.FluidFilters.get(this,i));failedFluidRules=java.util.List.copyOf(fluidRules);
        failedItems=items.stream().map(ItemStack::copy).toList();var fs=new java.util.ArrayList<net.neoforged.neoforge.fluids.FluidStack>();for(int i=0;i<fluids.getTanks();i++)fs.add(fluids.getFluidInTank(i));failedFluids=java.util.List.copyOf(fs);
        var rules=new java.util.ArrayList<dev.oriontech.neoforge.filter.SlotRule>();for(int i=0;i<items.size();i++)rules.add(dev.oriontech.neoforge.filter.SlotFilters.get(this,i));failedRules=java.util.List.copyOf(rules);
    }
    private java.util.List<ProcessingRecipe> searchRecipes=java.util.List.of();
    private int searchHash(){
        int fluidFilterHash=1;for(int i=0;i<fluids.getTanks();i++)fluidFilterHash=31*fluidFilterHash+dev.oriontech.neoforge.filter.FluidFilters.get(this,i).hashCode();
        int hash=selectedTier;
        for(int i=0;i<items.size();i++){var item=items.get(i);hash=31*hash+ItemStack.hashItemAndComponents(item);hash=31*hash+item.getCount();hash=31*hash+dev.oriontech.neoforge.filter.SlotFilters.get(this,i).hashCode();}
        for(int i=0;i<fluids.getTanks();i++){var fluid=fluids.tank(i).getFluid();hash=31*hash+fluid.getFluid().hashCode();hash=31*hash+fluid.getAmount();hash=31*hash+fluid.getComponents().hashCode();}
        return 31*hash+fluidFilterHash;
    }
    private long energy;
    private long inputTick = Long.MIN_VALUE;
    private long inputUsed;
    private int progress;
    private int selectedTier;
    private int status;
    private long activePowerPerTick;
    private int activeDuration;
    private ItemStack activeMold=ItemStack.EMPTY;
    private String meltingDust="";

    public SingleMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state,
                                    MachineKind kind, PowerTier physicalTier) {
        super(type, pos, state);
        this.kind = kind;
        this.rockGenerator = kind == MachineKind.ROCK_GENERATOR ? new RockGenerator(pos) : null;
        this.physicalTier = physicalTier;
        this.selectedTier = physicalTier.ordinal();
        items=NonNullList.withSize(kind.itemSlots(),ItemStack.EMPTY);
        fluids=new MachineFluidStorage(kind.fluidInputs(),kind.fluidOutputs(),this::setChanged,this::isRemoved);
        fluids.filter((i,f)->dev.oriontech.neoforge.filter.FluidFilters.allows(this,i,f));
        itemHandler=new net.neoforged.neoforge.items.wrapper.InvWrapper(this){
            @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate){return isRemoved()?stack:super.insertItem(slot,stack,simulate);}
            @Override public ItemStack extractItem(int slot,int amount,boolean simulate){return isRemoved()||slot<kind.itemInputs()?ItemStack.EMPTY:super.extractItem(slot,amount,simulate);}
        };
    }

    private ControlSensors sensors = ControlSensors.NONE;

    /** Bind during machine initialization, independently of removable control modules. */
    public void setControlSensors(ControlSensors sensors) {
        this.sensors = java.util.Objects.requireNonNull(sensors);
    }
    @Override public ControlSensors controlSensors() { return sensors; }

    @Nullable public ControlFaces controls;
    public Control control(Direction side){return controls==null ? null : controls.get(side);}
    public void setControl(Direction side,Control control){
        if(controls==null)controls=new ControlFaces(this);
        controls.set(side,control);
        if(controls.mask()==0)controls=null;
        setChanged();
        if(level instanceof ServerLevel server){
            server.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);
            server.updateNeighborsAt(worldPosition,getBlockState().getBlock());
            if(controls==null && module==null){
                var packet=net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
                for(var viewer:server.getChunkSource().chunkMap.getPlayers(new net.minecraft.world.level.ChunkPos(worldPosition),false))
                    viewer.connection.send(packet);
            }
        }
    }
    @Nullable private MachineModule module;
    public MachineModule module() { return module; }
    public void installModule(MachineModule value) { module=value; }
    @Override public void onLoad() {
        super.onLoad();
        if(module!=null) module.openNetwork();
    }
    @Override public void setRemoved() {
        if (rockGenerator != null) rockGenerator.close();
        if(module!=null) module.closeNetwork();
        super.setRemoved();
    }
    @Override public void setBlockState(BlockState state) {
        var old=getBlockState();
        super.setBlockState(state);
        if(module!=null && old.hasProperty(SingleMachineBlock.FACING) && state.hasProperty(SingleMachineBlock.FACING)
                && old.getValue(SingleMachineBlock.FACING)!=state.getValue(SingleMachineBlock.FACING)) module.facesChanged();
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries){
        var tag=new CompoundTag();
        tag.putInt("ControlFaces",controls==null?0:controls.mask());
        tag.putInt("ModuleFaces",module==null?0:module.localFaces());
        return tag;
    }
    @Override public void handleUpdateTag(CompoundTag tag,HolderLookup.Provider registries){
        int faces=tag.getInt("ControlFaces");
        controls=faces==0?null:new ControlFaces(this);
        if(controls!=null)controls.restoreMask(faces);
        int mask=tag.getInt("ModuleFaces");
        if(mask==0) module=null;
        else {
            if(module==null) module=new MachineModule(this);
            module.localFaces(mask);
        }
        requestModelDataUpdate();
        if(level!=null && level.isClientSide) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),8);
    }
    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket(){
        return module==null && controls==null?null:net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }
    @Override public void onDataPacket(net.minecraft.network.Connection connection,net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet,HolderLookup.Provider registries){
        handleUpdateTag(packet.getTag(),registries);
    }
    public MachineKind kind() { return kind; }
    public MachineFluidStorage fluids(){return fluids;}
    public net.neoforged.neoforge.items.IItemHandler itemHandler(){return itemHandler;}
    public PowerTier physicalTier() { return physicalTier; }
    public int selectedTier() { return selectedTier; }
    public int progress() { return progress; }
    public int effectiveDuration() { return activeDuration; }
    public int status() { return dev.oriontech.neoforge.tool.MachineWorkControl.paused(this)?6:status; }
    public boolean leakEnergy() {
        if (energy <= 0) return false;
        energy -= MachineLeakage.loss(energy);
        return true;
    }

    public long energy() { return energy; }
    public long capacity() { return physicalTier.capacity(); }
    /** Jade 같은 관찰 UI가 현재 대기 중이거나 배출 슬롯에 놓인 결과를 표시할 때 사용한다. */
    public java.util.List<ItemStack> jadeOutputItems() {
        var result = new java.util.ArrayList<ItemStack>();
        for (ItemStack stack : pendingItems) if (!stack.isEmpty()) result.add(stack.copy());
        for (int slot = kind.itemInputs(); slot < kind.itemSlots(); slot++) {
            ItemStack stack = items.get(slot);
            if (!stack.isEmpty()) result.add(stack.copy());
        }
        return java.util.List.copyOf(result);
    }
    private int activeRecipePower;

    public void selectTier(int delta) {
        int changed = Math.max(0, Math.min(physicalTier.ordinal(), selectedTier + delta));
        if (selectedTier != changed) {
            selectedTier = changed;
            setChanged();
        }
    }

    public static void tick(ServerLevel level, BlockPos pos, BlockState state, SingleMachineBlockEntity machine) {
        if (level.isClientSide) return;
        machine.tickMachine(level, pos, state);
    }

    // Preserve surplus fluids from the short-lived four-input mixer until a matching tank is available.
    private void keepMixerInput(FluidStack stack) {
        if (stack.isEmpty()) return;
        if (legacyMixerInputs == null) legacyMixerInputs = new java.util.ArrayList<>(2);
        legacyMixerInputs.add(stack);
    }

    private void restoreMixerInputs() {
        for (var it = legacyMixerInputs.iterator(); it.hasNext();) {
            var stack = it.next();
            stack.shrink(fluids.fill(stack, IFluidHandler.FluidAction.EXECUTE));
            if (stack.isEmpty()) it.remove();
        }
        if (legacyMixerInputs.isEmpty()) legacyMixerInputs = null;
    }

    private void tickMachine(ServerLevel level, BlockPos pos, BlockState state) {
        if (legacyMixerInputs != null) restoreMixerInputs();
        if(controls!=null)controls.sampleInput();
        if(module!=null) module.tick();
        long before=energy;
        boolean active = advanceProcessing();
        if(controls!=null)controls.publish(active,before-energy);
        updateActive(level, pos, state, active, state.getValue(SingleMachineBlock.ACTIVE));
    }

    /** 서버 틱 처리 본체. 월드 없이도 실제 소비/중지/완료를 검증할 수 있다. */
    boolean advanceProcessing() {
        if(isRemoved())return false;
        if(dev.oriontech.neoforge.tool.MachineWorkControl.paused(this)){status=6;return false;}
        status=0;
        if (rockGenerator != null) return advanceRockGenerator();
        if(activeDuration<=0&&pendingItems.isEmpty()&&pendingFluids.isEmpty()){
            var requested=module==null?null:module.start();
            if(requested!=null) beginBatch(requested,true);
            else if(!startOrdinaryBatch()) return false;
        }
        return advanceBatch();
    }

    // Committed ME inputs are refunded by MachineModule.dismantle. Discard only their pending results.
    public void cancelModuleBatch(){
        if(module==null || !module.working())return;
        clearBatch();
    }

    private void clearBatch() {
        pendingItems=java.util.List.of();pendingFluids=java.util.List.of();
        optionalFluids=java.util.List.of();pendingChance=java.util.List.of();
        progress=0;activeRecipePower=0;activePowerPerTick=0;activeDuration=0;
        activeMold=ItemStack.EMPTY;meltingDust="";
        setChanged();
    }

    private boolean advanceRockGenerator() {
        if (!(level instanceof ServerLevel server)) return false;
        int epoch = dev.oriontech.neoforge.filter.RecipeFilterEpoch.datapackGeneration;
        if (searchEpoch != epoch) {
            rockGenerator.close();
            searchRecipes = ProcessingRecipes.forMachine(kind, server.getRecipeManager(), false);
            searchEpoch = epoch;
        }
        var recipe = rockGenerator.select(server, searchRecipes, selectedTier);
        if (rockGenerator.waitingForChunk()) return false;
        if (activeDuration > 0 && rockGenerator.selectionUpdated()) {
            int steps = recipe == null ? 0 : selectedTier - recipe.tier().ordinal();
            if (recipe == null || !recipe.id().equals(rockGenerator.running)
                    || activePowerPerTick != overclockPower(recipe.fePerTick(), steps)
                    || activeDuration != durationFor(recipe.duration(), steps)
                    || pendingItems.size() != 1 || !ItemStack.matches(pendingItems.getFirst(), recipe.itemsOut().getFirst())) {
                clearBatch();
                rockGenerator.running = "";
            }
        }
        if (recipe == null) return false;
        var result = recipe.itemsOut().getFirst();
        var stored = items.getFirst();
        if (!stored.isEmpty() && (!ItemStack.isSameItemSameComponents(stored, result)
                || stored.getCount() + result.getCount() > result.getMaxStackSize())) {
            status = 2;
            return false;
        }
        if (!dev.oriontech.neoforge.filter.SlotFilters.allows((net.minecraft.world.level.block.entity.BlockEntity)this, 0, result)) {
            status = 7;
            return false;
        }
        if (activeDuration == 0) {
            rockGenerator.running = recipe.id();
            beginBatch(recipe, false);
        }
        return advanceBatch();
    }

    private java.util.List<ProcessingRecipe> ordinaryRecipes(){
        int epoch=dev.oriontech.neoforge.filter.RecipeFilterEpoch.generation;
        if(searchEpoch!=epoch){searchEpoch=epoch;failedSearch=false;searchRecipes=ProcessingRecipes.forMachine(kind,level==null?null:level.getRecipeManager(),false);}
        return searchRecipes;
    }

    ProcessingRecipe recipeForFill(String id) {
        if (rockGenerator != null) return null;
        for (var recipe : ordinaryRecipes())
            if (recipe.id().equals(id) && recipe.tier().ordinal() <= physicalTier.ordinal()) return recipe;
        return null;
    }

    private boolean startOrdinaryBatch(){
        var recipes = ordinaryRecipes();
        int fingerprint=searchHash();if(failedSearch&&lastSearchHash==fingerprint&&sameFailedSearch()){status=failedSearchStatus;return false;}
        ProcessingRecipe recipe=null;
        for(var candidate:recipes){
            if(!MachineRecipeIO.consume(candidate,kind,items,fluids,false))continue;
            if(kind==MachineKind.EXTRACTOR&&candidate.id().endsWith("/dust")){
                if(level!=null)DustMeltingRules.refreshServer();
                if(DustMeltingRules.blocks(candidate.itemsIn().getFirst(),false))continue;
            }
            if(candidate.tier().ordinal()>selectedTier){status=3;continue;}
            if(!MachineRecipeIO.output(candidate.itemsOut(),candidate.fluidsOut(),kind,items,fluids,false,(slot,stack)->dev.oriontech.neoforge.filter.SlotFilters.allows((net.minecraft.world.level.block.entity.BlockEntity)this,slot,stack))){status=MachineRecipeIO.outputCapacity(candidate.itemsOut(),candidate.fluidsOut(),kind,items,fluids)?7:2;continue;}
            recipe=candidate;status=0;break;
        }
        if(recipe==null){lastSearchHash=fingerprint;failedSearchStatus=status;failedSearch=true;rememberFailedSearch();progress=0;return false;}
        failedSearch=false;
        if(recipe.tier().ordinal()>selectedTier){status=3;return false;}
        if(!MachineRecipeIO.output(recipe.itemsOut(),recipe.fluidsOut(),kind,items,fluids,false,(slot,stack)->dev.oriontech.neoforge.filter.SlotFilters.allows((net.minecraft.world.level.block.entity.BlockEntity)this,slot,stack))){status=MachineRecipeIO.outputCapacity(recipe.itemsOut(),recipe.fluidsOut(),kind,items,fluids)?7:2;return false;}
        if(!MachineRecipeIO.consume(recipe,kind,items,fluids,true))return false;
        beginBatch(recipe,false);
        return true;
    }
    private void beginBatch(ProcessingRecipe recipe,boolean isolated){
        activeMold=isolated||kind.moldSlot()<0?ItemStack.EMPTY:items.get(kind.moldSlot()).copyWithCount(1);
        meltingDust=kind==MachineKind.EXTRACTOR&&recipe.id().endsWith("/dust")?recipe.id():"";
        pendingItems=recipe.itemsOut().stream().map(ItemStack::copy).toList();
        pendingFluids=recipe.fluidsOut().stream().map(net.neoforged.neoforge.fluids.FluidStack::copy).toList();
        var chanceTier=PowerTier.values()[Math.clamp(selectedTier,0,PowerTier.values().length-1)];
        pendingChance=recipe.chanceOutputs().stream().map(chance->new ProcessingRecipe.ChanceOutput(chance.stack(),chance.chanceAt(chanceTier))).toList();
        optionalFluids=recipe.chanceFluids().stream().filter(c->level!=null && level.random.nextDouble()<c.chance()).map(c->c.stack().copy()).toList();
        activeRecipePower=recipe.fePerTick();
        int overclocks=kind==MachineKind.DISASSEMBLER?0:selectedTier-recipe.tier().ordinal();
        activePowerPerTick=overclockPower(recipe.fePerTick(),overclocks);
        activeDuration=durationFor(recipe.duration(),overclocks);
        progress=0;setChanged();
    }
    private boolean advanceBatch(){
        boolean isolated=module!=null && module.working();
        if(isolated && !module.catalystsReady()){status=5;return false;}
        if(!meltingDust.isEmpty()){
            if(level!=null&&progress+1>=activeDuration)DustMeltingRules.refreshServer();
            if(MetalProcessingRecipes.dustBlocked(meltingDust,false)){status=4;return false;}
        }
        if(!activeMold.isEmpty()&&!ItemStack.isSameItemSameComponents(activeMold,items.get(kind.moldSlot()))){status=5;return false;}
        if(rockGenerator==null && !isolated && !MachineRecipeIO.output(pendingItems,pendingFluids,kind,items,fluids,false,(slot,stack)->dev.oriontech.neoforge.filter.SlotFilters.allows((net.minecraft.world.level.block.entity.BlockEntity)this,slot,stack))){status=MachineRecipeIO.outputCapacity(pendingItems,pendingFluids,kind,items,fluids)?7:2;return false;}
        if(energy<activePowerPerTick){status=1;return false;}
        energy-=activePowerPerTick;progress++;
        if(progress>=activeDuration){
            if(isolated) {
                var results=new java.util.ArrayList<MeBuffer.Stack>();
                for(var item:pendingItems) results.add(new MeBuffer.Stack(MeKey.of(item),item.getCount()));
                for(var fluid:pendingFluids) results.add(new MeBuffer.Stack(MeKey.of(fluid),fluid.getAmount()));
                for(var fluid:optionalFluids) results.add(new MeBuffer.Stack(MeKey.of(fluid),fluid.getAmount()));
                for(var chance:pendingChance) if(level!=null && level.random.nextDouble()<chance.chance())
                    results.add(new MeBuffer.Stack(MeKey.of(chance.stack()),chance.stack().getCount()));
                module.finish(results);
            } else deliverOrdinaryResults();
            optionalFluids=java.util.List.of();
            pendingChance=java.util.List.of();pendingItems=java.util.List.of();pendingFluids=java.util.List.of();
            progress=0;activeRecipePower=0;activePowerPerTick=0;activeDuration=0;
            activeMold=ItemStack.EMPTY;meltingDust="";
        }
        setChanged();return true;
    }
    private void deliverOrdinaryResults(){
        MachineRecipeIO.output(pendingItems,pendingFluids,kind,items,fluids,true,(slot,stack)->dev.oriontech.neoforge.filter.SlotFilters.allows((net.minecraft.world.level.block.entity.BlockEntity)this,slot,stack));
        for(var chance:pendingChance)if(level!=null&&level.random.nextDouble()<chance.chance()){
            var output=chance.stack().copy();
            // Roll once; optional output is discarded only when no eligible capacity remains.
            for(int slot=kind.itemInputs();slot<kind.itemSlots()&&!output.isEmpty();slot++){
                if(!dev.oriontech.neoforge.filter.SlotFilters.allows((net.minecraft.world.level.block.entity.BlockEntity)this,slot,output))continue;
                var held=items.get(slot);if(!held.isEmpty()&&!ItemStack.isSameItemSameComponents(held,output))continue;
                int moved=Math.min(output.getCount(),output.getMaxStackSize()-(held.isEmpty()?0:held.getCount()));
                if(moved>0){items.set(slot,output.copyWithCount((held.isEmpty()?0:held.getCount())+moved));output.shrink(moved);}
            }
        }
        for(var result:optionalFluids)fluids.fillOptionalOutput(result);
    }
    private static int durationFor(int baseDuration, int overclockSteps) {
        long divisor = 1L << Math.min(30, overclockSteps);
        return (int) Math.max(1L, (baseDuration + divisor - 1) / divisor);
    }

    private static long overclockPower(int basePower, int steps) {
        long power = basePower;
        for (int i = 0; i < steps; i++) power = power > Long.MAX_VALUE / 4 ? Long.MAX_VALUE : power * 4;
        return power;
    }

    private void updateActive(ServerLevel level, BlockPos pos, BlockState state, boolean active, boolean oldActive) {
        if (oldActive != active && state.hasProperty(SingleMachineBlock.ACTIVE)) {
            level.setBlock(pos, state.setValue(SingleMachineBlock.ACTIVE, active), 3);
        }
    }

    @Override protected Component getDefaultName() {
        return getBlockState().getBlock().getName();
    }

    @Override protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return new SingleMachineMenu(containerId, inventory, worldPosition, this);
    }

    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> contents) {
        items.clear();
        for(int i=0;i<Math.min(items.size(),contents.size());i++)items.set(i,contents.get(i));
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        controls=tag.contains("ControlFaces")?ControlFaces.load(this,tag.getCompound("ControlFaces")):null;
        if(module!=null) module.closeNetwork();
        module=null;
        if(tag.contains("MachineModule")){
            module=new MachineModule(this);
            module.load(tag.getCompound("MachineModule"),registries);
        }
        ContainerHelper.loadAllItems(tag, items, registries);
        if (kind == MachineKind.CHEMICAL_REACTOR && tag.getInt("MachineItemInputs") < 3) {
            // Move the three existing outputs past the new input, from last to first.
            for (int slot = 4; slot >= 2; slot--) items.set(slot + 1, items.get(slot));
            items.set(2, ItemStack.EMPTY);
            dev.oriontech.neoforge.filter.SlotFilters.expandReactorInputs(this);
            if (controls != null) controls.expandReactorInputs();
        }
        var storedTanks=tag.getList("MachineFluids",net.minecraft.nbt.Tag.TAG_COMPOUND);
        // 구형 반응기의 출력 2..4를 새 입력칸 뒤의 3..5로 옮긴다. 원본 NBT는 유지한다.
        if(kind==MachineKind.CHEMICAL_REACTOR&&(!tag.contains("MachineFluidInputs")||tag.getInt("MachineFluidInputs")==2)){
            storedTanks=storedTanks.copy();
            for(var value:storedTanks){var entry=(CompoundTag)value;int slot=entry.getInt("Slot");if(slot>=2)entry.putInt("Slot",slot+1);}
        }
        legacyMixerInputs = null;
        if (kind == MachineKind.MIXER && tag.getInt("MachineFluidInputs") == 4) {
            var old = new MachineFluidStorage(4, 1, () -> {}, () -> false);
            old.load(registries, storedTanks);
            fluids.tank(0).setFluid(old.getFluidInTank(0));
            fluids.tank(1).setFluid(old.getFluidInTank(1));
            fluids.tank(2).setFluid(old.getFluidInTank(4));
            for (int slot = 2; slot < 4; slot++) keepMixerInput(old.getFluidInTank(slot));
            dev.oriontech.neoforge.filter.FluidFilters.restoreMixerLayout(this);
            if (controls != null) controls.restoreMixerLayout();
        } else {
            fluids.load(registries,storedTanks);
            if (kind == MachineKind.MIXER && tag.contains("LegacyMixerInputs")) {
                for (var entry : tag.getList("LegacyMixerInputs", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                    keepMixerInput(FluidStack.parseOptional(registries, (CompoundTag) entry));
                }
            }
        }
        energy = Math.max(0, Math.min(physicalTier.capacity(), tag.getLong(ENERGY_TAG)));
        selectedTier = Math.max(0, Math.min(physicalTier.ordinal(), tag.getInt(SELECTED_TIER_TAG)));
        if (rockGenerator != null) {
            rockGenerator.close();
            rockGenerator.running = tag.getString("RockRecipe");
        }
        readBatch(tag,registries);
    }
    private void readBatch(CompoundTag tag,HolderLookup.Provider registries){
        progress = Math.max(0, tag.getInt(PROGRESS_TAG));
        activeRecipePower = tag.getInt("RecipePower");
        activePowerPerTick = tag.getLong("PowerPerTick");
        activeDuration = tag.getInt("Duration");
        activeMold=kind.moldSlot()<0?ItemStack.EMPTY:ItemStack.parseOptional(registries,tag.getCompound("ActiveMold"));
        meltingDust=tag.getString("MeltingDust");
        var savedItems=new java.util.ArrayList<ItemStack>();
        for(var value:tag.getList("PendingItems",net.minecraft.nbt.Tag.TAG_COMPOUND)){
            var stack=ItemStack.parseOptional(registries,(CompoundTag)value);if(!stack.isEmpty())savedItems.add(stack);
        }
        // 이전 단일 출력 배치는 투입이 끝난 상태 그대로 이어 간다.
        if(!tag.contains("PendingItems")&&tag.contains(PROCESSING_OUTPUT_TAG)){
            var stack=ItemStack.parseOptional(registries,tag.getCompound(PROCESSING_OUTPUT_TAG));if(!stack.isEmpty())savedItems.add(stack);
        }
        var chances=new java.util.ArrayList<ProcessingRecipe.ChanceOutput>();for(var value:tag.getList("PendingChance",net.minecraft.nbt.Tag.TAG_COMPOUND)){var entry=(CompoundTag)value;var stack=ItemStack.parseOptional(registries,entry.getCompound("stack"));if(!stack.isEmpty())chances.add(new ProcessingRecipe.ChanceOutput(stack,entry.getDouble("chance")));}pendingChance=java.util.List.copyOf(chances);
        pendingItems=java.util.List.copyOf(savedItems);
        var savedFluids=new java.util.ArrayList<net.neoforged.neoforge.fluids.FluidStack>();
        for(var value:tag.getList("PendingFluids",net.minecraft.nbt.Tag.TAG_COMPOUND)){
            var fluid=net.neoforged.neoforge.fluids.FluidStack.parseOptional(registries,(CompoundTag)value);if(!fluid.isEmpty())savedFluids.add(fluid);
        }
        pendingFluids=java.util.List.copyOf(savedFluids);
        var optional=new java.util.ArrayList<net.neoforged.neoforge.fluids.FluidStack>();
        for(var value:tag.getList("OptionalFluids",net.minecraft.nbt.Tag.TAG_COMPOUND)){
            var fluid=net.neoforged.neoforge.fluids.FluidStack.parseOptional(registries,(CompoundTag)value);
            if(!fluid.isEmpty())optional.add(fluid);
        }
        optionalFluids=java.util.List.copyOf(optional);
        if(module!=null && module.working()){
            module.checkSavedOutput(tag,"PendingItems",pendingItems.size());
            module.checkSavedOutput(tag,"PendingFluids",pendingFluids.size());
            module.checkSavedOutput(tag,"OptionalFluids",optionalFluids.size());
            module.checkSavedOutput(tag,"PendingChance",pendingChance.size());
        }
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if(controls!=null)tag.put("ControlFaces",controls.save());
        if(module!=null) tag.put("MachineModule",module.save(registries));
        ContainerHelper.saveAllItems(tag, items, registries);
        if (kind == MachineKind.CHEMICAL_REACTOR) tag.putInt("MachineItemInputs", kind.itemInputs());
        tag.put("MachineFluids",fluids.save(registries));
        tag.putInt("MachineFluidInputs",kind.fluidInputs());
        if (legacyMixerInputs != null) {
            var saved = new net.minecraft.nbt.ListTag();
            for (var stack : legacyMixerInputs) saved.add(stack.save(registries));
            tag.put("LegacyMixerInputs", saved);
        }
        tag.putLong(ENERGY_TAG, energy);
        tag.putInt(SELECTED_TIER_TAG, selectedTier);
        if (rockGenerator != null && activeDuration > 0) tag.putString("RockRecipe", rockGenerator.running);
        writeBatch(tag,registries);
        if(module!=null)module.preserveSavedOutputs(tag);
    }
    private void writeBatch(CompoundTag tag,HolderLookup.Provider registries){
        var optional=new net.minecraft.nbt.ListTag();
        for(var fluid:optionalFluids)optional.add(fluid.save(registries));
        tag.put("OptionalFluids",optional);
        var chances=new net.minecraft.nbt.ListTag();for(var chance:pendingChance){var entry=new CompoundTag();entry.put("stack",chance.stack().save(registries));entry.putDouble("chance",chance.chance());chances.add(entry);}tag.put("PendingChance",chances);
        tag.putInt(PROGRESS_TAG, progress);
        tag.putInt("RecipePower", activeRecipePower);
        tag.putLong("PowerPerTick", activePowerPerTick);
        tag.putInt("Duration", activeDuration);
        if(!activeMold.isEmpty())tag.put("ActiveMold",activeMold.save(registries));
        tag.putString("MeltingDust",meltingDust);
        var itemResults=new net.minecraft.nbt.ListTag();for(var stack:pendingItems)itemResults.add(stack.save(registries));tag.put("PendingItems",itemResults);
        var fluidResults=new net.minecraft.nbt.ListTag();for(var fluid:pendingFluids)fluidResults.add(fluid.save(registries));tag.put("PendingFluids",fluidResults);
    }

    @Override public int getContainerSize() { return kind.itemSlots(); }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        return dev.oriontech.neoforge.filter.SlotFilters.allows((net.minecraft.world.level.block.entity.BlockEntity)this,slot,stack)&&slot>=0&&slot<kind.itemInputs()&&(kind.acceptsUnassignedItems()||ProcessingRecipes.accepts(kind,slot,stack,false,level==null?null:level.getRecipeManager()));
    }
    @Override public void setItem(int slot, ItemStack stack) {
        var old=items.get(slot);
        if(!stack.isEmpty()&&!dev.oriontech.neoforge.filter.SlotFilters.allows((net.minecraft.world.level.block.entity.BlockEntity)this,slot,stack)
                &&!(ItemStack.isSameItemSameComponents(old,stack)&&stack.getCount()<=old.getCount()))return;
        super.setItem(slot, stack);
        if (slot == 0 && stack.getCount() > getMaxStackSize()) stack.setCount(getMaxStackSize());
    }

    @Override public long receiveInternalPower(Direction side, long amount, boolean simulate) {
        return receiveInternalPower(side, amount, physicalTier.voltage(), simulate);
    }
    @Override public long receiveInternalPower(Direction side, long amount, long voltage, boolean simulate) {
        long rated = physicalTier.voltage();
        if (isRemoved() || amount <= 0 || voltage <= 0 || voltage > rated) return 0;
        // GE checks wire load from simulated demand. Share 2 A across all faces and sources,
        // accounting for lower voltages in rated-voltage units as in the turbo charger.
        long now = level == null ? 0 : level.getGameTime();
        long used = inputTick == now ? inputUsed : 0;
        long remaining = (2 * rated - used) * voltage / rated;
        long accepted = Math.min(remaining, Math.min(amount, physicalTier.capacity() - energy));
        if (!simulate && accepted > 0) {
            inputTick = now;
            inputUsed = used + Math.ceilDiv(accepted * rated, voltage);
            energy += accepted;
            if(controls!=null && level!=null)controls.input.record(now,accepted);
            setChanged();
            MachineHazards.received(this, accepted, voltage);
        }
        return accepted;
    }
    @Override public long extractInternalPower(Direction side, long amount, boolean simulate) { return 0; }
    @Override public boolean canReceiveInternalPower(Direction side) { return !isRemoved() && energy < physicalTier.capacity(); }
    @Override public boolean canExtractInternalPower(Direction side) { return false; }
    @Override public long maximumInputVoltage(Direction side) { return physicalTier.voltage(); }
    // GE also compares this fault threshold with the source's nameplate current.
    // A higher rated supply is allowed. The receiver limits actual demand above.
    @Override public long maximumInputMicroAmps(Direction side, long voltage) { return Long.MAX_VALUE; }
    @Override public void failFromInputOvercurrent(Direction side, long voltage, long incomingMicroAmps) { }
    @Override public void failFromInputOvervoltage(Direction side, long voltage) {
        MachineDestruction.destroy(this);
    }
}


