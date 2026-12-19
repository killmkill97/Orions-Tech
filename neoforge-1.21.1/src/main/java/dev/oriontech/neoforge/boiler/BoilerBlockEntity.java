package dev.oriontech.neoforge.boiler;

import dev.oriontech.neoforge.registry.ModFluids;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** 연료 슬롯·잔여물 슬롯과 물 입력/증기 출력 능력을 가진 단일 보일러. */
public final class BoilerBlockEntity extends BaseContainerBlockEntity {
    private final BoilerCycle cycle;
    private NonNullList<ItemStack> items = NonNullList.withSize(2, ItemStack.EMPTY);
    private final IFluidHandler external = new BoilerFluids(false, false);
    private final IFluidHandler waterContainer = new BoilerFluids(true, false);
    private final IFluidHandler steamContainer = new BoilerFluids(false, true);

    public BoilerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);cycle=new BoilerCycle(state.getBlock() instanceof BoilerBlock block?block.productionRate():BoilerCycle.RATE);
    }
    public BoilerCycle cycle() { return cycle; }
    public IFluidHandler handler() { return external; }
    public IFluidHandler waterContainer() { return waterContainer; }
    public IFluidHandler steamContainer() { return steamContainer; }
    /** FluidStack.is의 정확한 ID 비교 대신 물 원천과 흐르는 물을 같은 유체로 받는다. */
    public static boolean isWater(FluidStack fluid) { return !fluid.isEmpty() && Fluids.WATER.isSame(fluid.getFluid()); }
    public static int fuelTime(ItemStack stack) { return stack.isEmpty() ? 0 : stack.getBurnTime(RecipeType.SMELTING); }
    private int ignite() {
        ItemStack fuel = items.get(0);
        int time = fuelTime(fuel);
        if (time <= 0) return 0;
        ItemStack remainder = fuel.getCraftingRemainingItem();
        if(!remainder.isEmpty()&&!dev.oriontech.neoforge.filter.SlotFilters.allows((BlockEntity)this,1,remainder))return 0;
        ItemStack output = items.get(1);
        if (!remainder.isEmpty() && !output.isEmpty() && (!ItemStack.isSameItemSameComponents(remainder, output)
                || output.getCount() + remainder.getCount() > output.getMaxStackSize())) return 0;
        fuel.shrink(1);
        if (!remainder.isEmpty()) {
            if (output.isEmpty()) items.set(1, remainder.copy()); else output.grow(remainder.getCount());
        }
        return time;
    }
    public static void tick(ServerLevel level, BlockPos pos, BlockState state, BoilerBlockEntity boiler) {
        int heat = boiler.cycle.heat(), fuel = boiler.cycle.burnRemaining(), water = boiler.cycle.water(), steam = boiler.cycle.steam();
        boiler.cycle.tick(boiler::ignite,dev.oriontech.neoforge.tool.MachineWorkControl.paused(boiler)||!dev.oriontech.neoforge.filter.FluidFilters.allows(boiler,1,new FluidStack(ModFluids.STEAM.get(),1)));
        boolean lit = boiler.cycle.burning();
        if (state.getValue(BoilerBlock.LIT) != lit) level.setBlock(pos, state.setValue(BoilerBlock.LIT, lit), 3);
        if (heat != boiler.cycle.heat() || fuel != boiler.cycle.burnRemaining() || water != boiler.cycle.water()
                || steam != boiler.cycle.steam() || lit) boiler.setChanged();
    }
    private void rupture() {
        // onRemove가 일반 파괴 때만 인벤토리를 드롭하도록 폭발 전에 모두 비운다.
        items.clear(); setChanged();
        dev.oriontech.neoforge.machine.MachineDestruction.destroy(this);
    }
    private final class BoilerFluids implements dev.oriontech.neoforge.pipe.IndexedFluidInput {
        @Override public int fillTank(int slot,FluidStack fluid,FluidAction action) {
            return slot==0?fill(fluid,action):0;
        }
        private final boolean waterOnly;
        private final boolean steamOnly;
        private BoilerFluids(boolean waterOnly, boolean steamOnly) { this.waterOnly = waterOnly; this.steamOnly = steamOnly; }
        @Override public int getTanks() { return waterOnly || steamOnly ? 1 : 2; }
        @Override public FluidStack getFluidInTank(int tank) {
            if (isRemoved() || tank < 0 || tank >= getTanks()) return FluidStack.EMPTY;
            return tank == 0 && !steamOnly ? stack(false, cycle.water()) : stack(true, cycle.steam());
        }
        @Override public int getTankCapacity(int tank) { return tank >= 0 && tank < getTanks() ? BoilerCycle.CAPACITY : 0; }
        @Override public boolean isFluidValid(int tank, FluidStack fluid) { return !steamOnly && tank == 0 && isWater(fluid)&&dev.oriontech.neoforge.filter.FluidFilters.allows(BoilerBlockEntity.this,0,fluid); }
        @Override public int fill(FluidStack resource, FluidAction action) {
            if (steamOnly || isRemoved() || !isWater(resource)||!dev.oriontech.neoforge.filter.FluidFilters.allows(BoilerBlockEntity.this,0,resource)) return 0;
            int filled = cycle.fillWater(resource.getAmount(), action.execute());
            if (action.execute() && filled > 0) {
                if (cycle.ruptured()) rupture(); else setChanged();
            }
            return filled;
        }
        @Override public FluidStack drain(FluidStack resource, FluidAction action) {
            if (resource.isEmpty() || (waterOnly ? !isWater(resource) : !resource.is(ModFluids.STEAM.get()))) return FluidStack.EMPTY;
            return drain(resource.getAmount(), action);
        }
        @Override public FluidStack drain(int maxDrain, FluidAction action) {
            if (isRemoved()) return FluidStack.EMPTY;
            int amount = waterOnly ? cycle.drainWater(maxDrain, action.execute()) : cycle.drainSteam(maxDrain, action.execute());
            if (action.execute() && amount > 0) setChanged();
            return stack(!waterOnly, amount);
        }
    }
    private static FluidStack stack(boolean steam, int amount) {
        return amount <= 0 ? FluidStack.EMPTY : new FluidStack(steam ? ModFluids.STEAM.get() : Fluids.WATER, amount);
    }
    @Override protected Component getDefaultName() { return Component.translatable(getBlockState().getBlock().getDescriptionId()); }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) { return new BoilerMenu(id, inventory, worldPosition); }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> contents) { items = contents; }
    @Override public int getContainerSize() { return 2; }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return dev.oriontech.neoforge.filter.SlotFilters.allows((BlockEntity)this,slot,stack)&&slot == 0 && fuelTime(stack) > 0; }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries); ContainerHelper.saveAllItems(tag, items, registries);
        tag.putInt("Heat", cycle.heat()); tag.putInt("BurnRemaining", cycle.burnRemaining()); tag.putInt("BurnTotal", cycle.burnTotal());
        tag.putInt("Water", cycle.water()); tag.putInt("Steam", cycle.steam());
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries); ContainerHelper.loadAllItems(tag, items, registries);
        cycle.restore(tag.contains("Heat") ? tag.getInt("Heat") : BoilerCycle.AMBIENT,
                tag.getInt("BurnRemaining"), tag.getInt("BurnTotal"), tag.getInt("Water"), tag.getInt("Steam"));
    }
}

