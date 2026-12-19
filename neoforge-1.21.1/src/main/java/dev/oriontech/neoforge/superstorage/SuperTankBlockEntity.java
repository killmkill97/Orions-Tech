package dev.oriontech.neoforge.superstorage;

import dev.oriontech.neoforge.registry.ModTanks;
import dev.oriontech.neoforge.registry.ModSuperStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

public final class SuperTankBlockEntity extends SuperStorageEntity implements MenuProvider {
    private final SuperStorageTier tier;
    private final FluidTank storage;
    private boolean voidMode;
    private boolean displayBuckets;
    private final IFluidHandler handler = new IFluidHandler() {
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int tank) { return tank == 0 ? storedFluid() : FluidStack.EMPTY; }
        @Override public int getTankCapacity(int tank) { return tank == 0 ? capacity() : 0; }
        @Override public boolean isFluidValid(int tank, FluidStack fluid) { return tank == 0 && !fluid.isEmpty()&&storage.isFluidValid(canonicalizeFlowingFluid(fluid)); }
        @Override public int fill(FluidStack fluid, FluidAction action) {
            if (fluid.isEmpty()) return 0;
            FluidStack normalized = canonicalizeFlowingFluid(fluid);
            FluidStack current = storage.getFluid();
            if (!storage.isFluidValid(normalized)
                    || !current.isEmpty() && !FluidStack.isSameFluidSameComponents(current, normalized)) return 0;
            int stored = Math.min(normalized.getAmount(), Math.max(0, capacity() - current.getAmount()));
            if (stored > 0) storage.fill(normalized.copyWithAmount(stored), action);
            return voidMode ? normalized.getAmount() : stored;
        }
        @Override public FluidStack drain(FluidStack fluid, FluidAction action) { return storage.drain(fluid, action); }
        @Override public FluidStack drain(int amount, FluidAction action) { return storage.drain(amount, action); }
    };

    public SuperTankBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.tier = state.getBlock() instanceof SuperTankBlock block ? block.tier() : SuperStorageTier.LV;
        this.storage = new FluidTank(tier.fluidCapacity()) {
            @Override public boolean isFluidValid(FluidStack stack){return dev.oriontech.neoforge.filter.FluidFilters.allows(SuperTankBlockEntity.this,0,stack);}
            @Override protected void onContentsChanged() { contentsChanged(); }
        };
    }

    private static FluidStack canonicalizeFlowingFluid(FluidStack fluid) {
        Fluid canonical = fluid.getFluid() == Fluids.FLOWING_WATER ? Fluids.WATER
                : fluid.getFluid() == Fluids.FLOWING_LAVA ? Fluids.LAVA : fluid.getFluid();
        if (canonical == fluid.getFluid()) return fluid;
        FluidStack normalized = new FluidStack(canonical, fluid.getAmount());
        normalized.applyComponents(fluid.getComponents().asPatch());
        return normalized;
    }

    public int capacity() { return tier.fluidCapacity(); }
    public int amount() { return storage.getFluidAmount(); }
    public boolean displayBuckets() { return displayBuckets; }
    public void setDisplayBuckets(boolean enabled) {
        if (displayBuckets == enabled) return;
        displayBuckets = enabled;
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }
    public boolean voidMode() { return voidMode; }
    public void setVoidMode(boolean enabled) {
        if (voidMode == enabled) return;
        voidMode = enabled;
        contentsChanged();
    }
    public FluidStack storedFluid() { return storage.getFluid().copy(); }
    public IFluidHandler handler() { return handler; }

    @Override protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        voidMode = input.getOrDefault(ModSuperStorage.TANK_VOID_MODE.get(), false);
        displayBuckets = input.getOrDefault(ModSuperStorage.TANK_DISPLAY_BUCKETS.get(), false);
        SimpleFluidContent content = input.get(ModTanks.CONTENT.get());
        if (content != null) storage.setFluid(canonicalizeFlowingFluid(content.copy()));
    }

    @Override protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (!storage.getFluid().isEmpty()) builder.set(ModTanks.CONTENT.get(), SimpleFluidContent.copyOf(storage.getFluid()));
        if (voidMode) builder.set(ModSuperStorage.TANK_VOID_MODE.get(), true);
        if (displayBuckets) builder.set(ModSuperStorage.TANK_DISPLAY_BUCKETS.get(), true);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Storage", storage.writeToNBT(registries, new CompoundTag()));
        tag.putBoolean("VoidMode", voidMode);
        tag.putBoolean("DisplayBuckets", displayBuckets);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        storage.readFromNBT(registries, tag.getCompound("Storage"));
        storage.setFluid(canonicalizeFlowingFluid(storage.getFluid()));
        voidMode = tag.getBoolean("VoidMode");
        displayBuckets = tag.getBoolean("DisplayBuckets");
    }

    public boolean stores(Fluid key) { return storage.getFluid().getFluid()==key; }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new SuperTankMenu(id, inventory, worldPosition);
    }
}
