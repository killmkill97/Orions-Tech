package dev.oriontech.neoforge.generator;

import dev.gridengineering.energy.*;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.registry.ModGenerators;
import dev.oriontech.neoforge.redstone.*;
import dev.oriontech.neoforge.tool.MachineWorkControl;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import java.util.*;

public final class GeneratorBlockEntity extends BlockEntity implements InternalPowerEndpoint, ConfiguredPowerSource, MenuProvider, ControlHost {
    private ControlFaces controls;
    @Override public Control control(Direction side){return controls==null?null:controls.get(side);}
    @Override public void setControl(Direction side,Control port){
        if(controls==null)controls=new ControlFaces(this);
        controls.set(side,port);
        if(controls.mask()==0)controls=null;
        setChanged();
        if(level instanceof ServerLevel server){
            server.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);
            server.updateNeighborsAt(worldPosition,getBlockState().getBlock());
        }
    }
    int moduleCount(){return controls==null?0:Integer.bitCount(controls.mask());}
    public boolean redstonePaused(){return controls!=null && controls.paused;}
    private void publish(){
        if(controls==null)return;
        var reason=switch(status){
            case 3 -> Control.Reason.OUTPUT_FULL;
            case 6 -> MachineWorkControl.manual(this)?Control.Reason.MANUAL:Control.Reason.REDSTONE;
            default -> null;
        };
        int watts=Math.toIntExact(buffer.generated());
        controls.publish(new Control.Sample(watts>0,reason,0,0,0,0,buffer.energy(),watts));
    }
    public static final int FUEL_CAPACITY = 8000;
    private final GeneratorBuffer buffer = new GeneratorBuffer();
    private long deliveryLimit;
    public boolean usesFractionalOutput(){return deliveryLimit%tier.voltage()!=0;}
    private final TimedFuelBurn burn = new TimedFuelBurn();
    public long remainingFuelEnergy(){return burn.remaining();}
    private final PowerTier tier;
    private final net.minecraft.resources.ResourceLocation kind;
    private final Map<Fluid, RecipeHolder<GeneratorRecipe>> recipeCache = new HashMap<>();
    private int status;
    private final FluidTank fuel = new FluidTank(FUEL_CAPACITY) {
        @Override public boolean isFluidValid(FluidStack stack) { return !isRemoved() && recipe(stack.getFluid()) != null && dev.oriontech.neoforge.filter.FluidFilters.allows(GeneratorBlockEntity.this,0,stack); }
        @Override public int fill(FluidStack stack, FluidAction action) { return isRemoved() ? 0 : super.fill(stack, action); }
        @Override public FluidStack drain(int amount, FluidAction action) { return isRemoved() ? FluidStack.EMPTY : super.drain(amount, action); }
        @Override public FluidStack drain(FluidStack stack, FluidAction action) { return isRemoved() ? FluidStack.EMPTY : super.drain(stack, action); }
        @Override protected void onContentsChanged() { setChanged(); }
    };
    public GeneratorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, PowerTier tier, net.minecraft.resources.ResourceLocation kind) {
        super(type, pos, state); this.tier = tier; this.kind = kind; this.deliveryLimit=tier.voltage();
    }
    public PowerTier tier() { return tier; }
    public GeneratorBuffer buffer() { return buffer; }
    public FluidTank fuel() { return fuel; }
    public long capacity() { return tier.capacity(); }
    public int status() { return dev.oriontech.neoforge.tool.MachineWorkControl.paused(this)?6:status; }
    public Direction output() { return getBlockState().getValue(GeneratorBlock.OUTPUT); }
    public void setOutput(Direction face) {
        if (level == null || level.isClientSide || output() == face) return;
        level.setBlock(worldPosition, getBlockState().setValue(GeneratorBlock.OUTPUT, face), 3);
        level.invalidateCapabilities(worldPosition);
        level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
    }
    public RecipeHolder<GeneratorRecipe> recipe(Fluid fluid) {
        if (level == null) return null;
        var manager = level.getRecipeManager();
        var cached = recipeCache.get(fluid);
        if (cached != null && manager.byKey(cached.id()).orElse(null) == cached) return cached;
        var found = manager.getAllRecipesFor(ModGenerators.RECIPE_TYPE.get()).stream()
                .filter(holder -> holder.value().generator().equals(kind) && holder.value().fluid() == fluid && holder.value().outputLimit(tier)>0)
                .min(Comparator.comparing(holder -> holder.id().toString())).orElse(null);
        if (found == null) recipeCache.remove(fluid); else recipeCache.put(fluid, found);
        return found;
    }
    public static void tick(ServerLevel level, BlockPos pos, BlockState state, GeneratorBlockEntity generator) {
        if(generator.controls!=null)generator.controls.sampleInput();
        if(dev.oriontech.neoforge.tool.MachineWorkControl.paused(generator)){
            generator.buffer.generate(0,1,1,generator.tier.voltage(),generator.capacity());
            generator.status=6;MachineWorkControl.deactivate(generator);
            generator.publish();
            return;
        }
        var found = generator.recipe(generator.fuel.getFluid().getFluid());
        int used=0;
        boolean timed=generator.burn.active()||found!=null&&found.value().durationTicks()>1;
        boolean active;
        if(timed){
            if(!generator.burn.active()&&found!=null){
                var r=found.value();
                used=generator.burn.begin(generator.fuel.getFluidAmount(),r.fluidAmount(),r.energy(),r.durationTicks(),r.outputLimit(generator.tier),generator.capacity(),generator.buffer.energy());
                if(used>0){
                    generator.deliveryLimit=r.outputLimit(generator.tier);
                    generator.fuel.drain(used,net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
                }
            }
            long amount=generator.burn.generate(Math.min(generator.deliveryLimit,Math.max(0,generator.capacity()-generator.buffer.energy())));
            generator.buffer.acceptGeneration(amount,generator.capacity(),generator.burn.parallels());
            active=amount>0;
        }else{
            used=found==null?generator.buffer.generate(0,1,1,generator.tier.voltage(),generator.capacity())
                :generator.buffer.generate(generator.fuel.getFluidAmount(),found.value().fluidAmount(),found.value().energy(),found.value().outputLimit(generator.tier),generator.capacity());
            if(used>0){
                generator.deliveryLimit=found.value().outputLimit(generator.tier);
                generator.fuel.drain(used,net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            }
            active=used>0;
        }
        generator.status = active ? 0 : generator.burn.active()?3:generator.fuel.isEmpty() ? 1 : found == null ? 2
                : generator.capacity() - generator.buffer.energy() < found.value().energy() ? 3
                : generator.fuel.getFluidAmount() < found.value().fluidAmount() ? 4 : 5;
        if (state.getValue(GeneratorBlock.ACTIVE) != active) level.setBlock(pos, state.setValue(GeneratorBlock.ACTIVE, active), 3);
        if (active) generator.setChanged();
        generator.publish();
    }
    private long tick() { return level == null ? 0 : level.getGameTime(); }
    @Override public long receiveInternalPower(Direction side, long amount, boolean simulate) { return 0; }
    @Override public boolean canReceiveInternalPower(Direction side) { return false; }
    @Override public boolean canExtractInternalPower(Direction side) { return !isRemoved() && side == output(); }
    @Override public long extractInternalPower(Direction side, long amount, boolean simulate) {
        if (!canExtractInternalPower(side)) return 0;
        long extracted = buffer.extract(tick(), amount, deliveryLimit, simulate);
        if (!simulate && extracted > 0) setChanged();
        return extracted;
    }
    @Override public long getOutputVoltage() { return tier.voltage(); }
    @Override public long getOutputAmps() { return Math.ceilDiv(deliveryLimit,tier.voltage()); }
    @Override public long getAvailableOutputPower() { return isRemoved() ? 0 : buffer.available(tick(), deliveryLimit); }
    @Override public boolean canOutputToGrid(Direction side) { return canExtractInternalPower(side); }
    @Override public Component getDisplayName() { return Component.translatable(getBlockState().getBlock().getDescriptionId()); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new GeneratorMenu(id, inventory, worldPosition); }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        if(controls!=null)tag.put("ControlFaces",controls.save());
        super.saveAdditional(tag, registries); tag.putLong("DeliveryLimit",deliveryLimit); tag.putLong("BurnRemaining",burn.remaining());tag.putLong("BurnRate",burn.perTick());tag.putInt("BurnParallels",burn.parallels());tag.putLong("Energy", buffer.energy()); tag.put("Fuel", fuel.writeToNBT(registries, new CompoundTag()));
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        controls=tag.contains("ControlFaces")?ControlFaces.load(this,tag.getCompound("ControlFaces")):null;
        super.loadAdditional(tag, registries); deliveryLimit=Math.clamp(tag.getLong("DeliveryLimit"),tier.voltage(),Integer.MAX_VALUE); buffer.restore(tag.getLong("Energy"), capacity());burn.restore(tag.getLong("BurnRemaining"),tag.getLong("BurnRate"),tag.getInt("BurnParallels")); fuel.readFromNBT(registries, tag.getCompound("Fuel")); recipeCache.clear();
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){
        var tag=new CompoundTag();
        tag.putInt("ModuleMask",controls==null?0:controls.mask());
        return tag;
    }
    @Override public void handleUpdateTag(CompoundTag tag,HolderLookup.Provider lookup){
        int mask=tag.getInt("ModuleMask");
        if(mask==(controls==null?0:controls.mask()))return;
        controls=mask==0?null:new ControlFaces(this);
        if(controls!=null)controls.restoreMask(mask);
        requestModelDataUpdate();
        if(level!=null && level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),8);
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    @Override public void onDataPacket(net.minecraft.network.Connection connection,ClientboundBlockEntityDataPacket packet,HolderLookup.Provider lookup){
        handleUpdateTag(packet.getTag(),lookup);
    }
}


