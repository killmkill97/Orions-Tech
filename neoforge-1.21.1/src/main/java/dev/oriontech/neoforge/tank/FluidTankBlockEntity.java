package dev.oriontech.neoforge.tank;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/** 일반 탱크는 블록 재질별 용량, 크리에이티브는 선택 유체의 무한 공급 또는 모든 유체 삭제. */
public final class FluidTankBlockEntity extends BlockEntity implements MenuProvider {
    private final boolean creative;
    private boolean trash;
    private Fluid selected = Fluids.EMPTY;
    private Fluid lastSynced = Fluids.EMPTY;
    private int lastFillStep = -1;
    private final FluidTank storage;
    private final IFluidHandler handler = new IFluidHandler() {
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int tank) { return displayedFluid(); }
        @Override public int getTankCapacity(int tank) { return creative ? Integer.MAX_VALUE : capacity(); }
        @Override public boolean isFluidValid(int tank, FluidStack fluid) { return tank==0&&!fluid.isEmpty()&&(creative?trash:storage.isFluidValid(canonicalizeFlowingFluid(fluid))); }
        @Override public int fill(FluidStack offered, FluidAction action) {
            if (offered.isEmpty()) return 0;
            return creative ? (trash ? offered.getAmount() : 0) : storage.fill(canonicalizeFlowingFluid(offered), action);
        }
        @Override public FluidStack drain(FluidStack requested, FluidAction action) {
            if (!creative) return storage.drain(requested, action);
            if (trash || selected == Fluids.EMPTY || requested.isEmpty()
                    || !FluidStack.isSameFluidSameComponents(requested, new FluidStack(selected, 1))) return FluidStack.EMPTY;
            return new FluidStack(selected, requested.getAmount());
        }
        @Override public FluidStack drain(int maxDrain, FluidAction action) {
            if (!creative) return storage.drain(maxDrain, action);
            return trash || selected == Fluids.EMPTY || maxDrain <= 0 ? FluidStack.EMPTY : new FluidStack(selected, maxDrain);
        }
    };

    public FluidTankBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, boolean creative) {
        super(type, pos, state); this.creative = creative;
        storage = new FluidTank(state.getBlock() instanceof FluidTankBlock block ? block.capacity() : FluidTankBlock.STEEL_CAPACITY) {
            @Override public boolean isFluidValid(FluidStack stack){return dev.oriontech.neoforge.filter.FluidFilters.allows(FluidTankBlockEntity.this,0,stack);}
            @Override protected void onContentsChanged() { contentsChanged(false); }
        };
    }
    public int capacity() { return storage.getCapacity(); }
    private static FluidStack canonicalizeFlowingFluid(FluidStack fluid) {
        Fluid canonical = fluid.getFluid() == Fluids.FLOWING_WATER ? Fluids.WATER
                : fluid.getFluid() == Fluids.FLOWING_LAVA ? Fluids.LAVA : fluid.getFluid();
        if (canonical == fluid.getFluid()) return fluid;
        FluidStack normalized = new FluidStack(canonical, fluid.getAmount());
        normalized.applyComponents(fluid.getComponents().asPatch());
        return normalized;
    }
    public boolean creative() { return creative; }
    public boolean trash() { return trash; }
    public Fluid selectedFluid() { return selected; }
    public IFluidHandler handler() { return handler; }
    public FluidStack storedFluid() { return storage.getFluid().copy(); }
    @Override protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        var content = input.get(dev.oriontech.neoforge.registry.ModTanks.CONTENT.get());
        if (!creative && content != null) storage.setFluid(canonicalizeFlowingFluid(content.copy()));
    }
    @Override protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (!creative && !storage.getFluid().isEmpty()) builder.set(dev.oriontech.neoforge.registry.ModTanks.CONTENT.get(),
                net.neoforged.neoforge.fluids.SimpleFluidContent.copyOf(storage.getFluid()));
    }
    public int amount() { return creative ? (trash || selected == Fluids.EMPTY ? 0 : capacity()) : storage.getFluidAmount(); }
    public FluidStack displayedFluid() {
        if (!creative) return storage.getFluid().copy();
        return trash || selected == Fluids.EMPTY ? FluidStack.EMPTY : new FluidStack(selected, Integer.MAX_VALUE);
    }
    public void select(Fluid fluid) {
        if (!creative) return;
        selected = fluid; contentsChanged(true);
    }
    public void setTrash(boolean enabled) {
        if (!creative || trash == enabled) return;
        trash = enabled; contentsChanged(true);
    }
    private void contentsChanged(boolean force) {
        setChanged();
        if (level == null || level.isClientSide) return;
        Fluid fluid = creative ? selected : storage.getFluid().getFluid();
        int step = amount() * 64 / capacity();
        if (force || fluid != lastSynced || step != lastFillStep) {
            lastSynced = fluid; lastFillStep = step;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
        }
    }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("Trash", trash);
        tag.putString("SelectedFluid", net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(selected).toString());
        tag.put("Storage", storage.writeToNBT(registries, new CompoundTag()));
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        trash = tag.getBoolean("Trash");
        var id = net.minecraft.resources.ResourceLocation.tryParse(tag.getString("SelectedFluid"));
        selected = id == null ? Fluids.EMPTY : net.minecraft.core.registries.BuiltInRegistries.FLUID.get(id);
        storage.readFromNBT(registries, tag.getCompound("Storage"));
        storage.setFluid(canonicalizeFlowingFluid(storage.getFluid()));
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new FluidTankMenu(id, inventory, worldPosition);
    }
}
