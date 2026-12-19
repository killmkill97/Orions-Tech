package dev.spacedcore.block.entity;

import dev.spacedcore.block.FluidHatchBlock;
import dev.spacedcore.block.RoomBridgeBlock;
import dev.spacedcore.menu.FluidHatchMenu;
import dev.spacedcore.multiblock.MultiblockPart;
import dev.spacedcore.multiblock.PartRole;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.voltage.NFVoltageTier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.IMenuProviderExtension;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

public final class FluidHatchBlockEntity extends BlockEntity
        implements MultiblockPart, MenuProvider, IMenuProviderExtension {
    private static final String FLUID_TAG = "Fluid";
    private static final String AMOUNT_TAG = "Amount";
    private static final String FILTER_FLUID_TAG = "FilterFluid";

    private FluidStack fluid = FluidStack.EMPTY;
    private Fluid outputFilter = Fluids.EMPTY;
    private final IFluidHandler fluidHandler = new HatchTank();
    private final ContainerData menuData = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case FluidHatchMenu.DATA_FLUID_ID -> NFContent.clientFluidId(FluidHatchBlockEntity.this.fluid.getFluid());
                case FluidHatchMenu.DATA_FLUID_AMOUNT -> FluidHatchBlockEntity.this.fluid.getAmount();
                case FluidHatchMenu.DATA_FILTER_FLUID_ID ->
                        BuiltInRegistries.FLUID.getId(FluidHatchBlockEntity.this.outputFilter);
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return FluidHatchMenu.DATA_COUNT;
        }
    };

    public FluidHatchBlockEntity(BlockPos pos, BlockState state) {
        super(NFContent.FLUID_HATCH_BLOCK_ENTITY.get(), pos, state);
    }

    public static void serverTickBridge(
            Level level,
            BlockPos pos,
            BlockState state,
            FluidHatchBlockEntity hatch
    ) {
        if (!level.isClientSide && state.getBlock() instanceof RoomBridgeBlock bridge
                && bridge.kind() == RoomBridgeBlock.Kind.FLUID) {
            hatch.pushFront(level, state);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        dev.oriontech.neoforge.hatch.HatchAutomation.schedule(this);
    }

    @Override
    public Component getDisplayName() {
        return this.getBlockState().getBlock().getName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new FluidHatchMenu(containerId, inventory, this);
    }

    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
        buffer.writeLong(this.capacityMb());
        buffer.writeBoolean(this.role() == PartRole.FLUID_OUTPUT);
    }

    @Override
    public PartRole role() {
        return this.getBlockState().getBlock() instanceof FluidHatchBlock block
                ? block.role()
                : PartRole.FLUID_INPUT;
    }

    @Override
    public NFVoltageTier tier() {
        return this.getBlockState().getBlock() instanceof FluidHatchBlock block
                ? block.tier()
                : NFVoltageTier.LV;
    }

    public long capacityMb() {
        return this.getBlockState().getBlock() instanceof FluidHatchBlock block
                ? block.capacityMb()
                : 32_000L;
    }

    public IFluidHandler getFluidHandler() {
        return this.fluidHandler;
    }

    public IFluidHandler getFluidHandler(@Nullable Direction side) {
        return new SidedTank(side);
    }

    public int fillFluid(FluidStack stack, boolean execute) {
        return this.fluidHandler.fill(
                stack,
                execute ? IFluidHandler.FluidAction.EXECUTE : IFluidHandler.FluidAction.SIMULATE
        );
    }

    public FluidStack storedFluid() {
        return this.fluid.copy();
    }

    public ContainerData menuData() {
        return this.menuData;
    }

    public Fluid outputFilter() {
        return this.role() == PartRole.FLUID_OUTPUT ? this.outputFilter : Fluids.EMPTY;
    }

    /** Sets the persistent recipe-output filter. Empty clears the filter. */
    public boolean setOutputFilter(Fluid filter) {
        if (this.role() != PartRole.FLUID_OUTPUT) {
            return false;
        }
        Fluid normalized = filter == null ? Fluids.EMPTY : filter;
        if (this.outputFilter == normalized) {
            return true;
        }
        this.outputFilter = normalized;
        this.setChanged();
        if (this.level != null) {
            this.level.sendBlockUpdated(
                    this.worldPosition,
                    this.getBlockState(),
                    this.getBlockState(),
                    net.minecraft.world.level.block.Block.UPDATE_CLIENTS
            );
        }
        return true;
    }

    /** Drains one exact coolant operation without allowing partial consumption. */
    public boolean drainFluid(Fluid expected, int amount, boolean execute) {
        if (expected == Fluids.EMPTY || amount <= 0 || this.fluid.isEmpty()
                || !this.fluid.is(expected) || this.fluid.getAmount() < amount) {
            return false;
        }
        if (execute) {
            this.fluid.shrink(amount);
            if (this.fluid.isEmpty()) {
                this.fluid = FluidStack.EMPTY;
            }
            this.setChanged();
        }
        return true;
    }

    private void pushFront(Level level, BlockState state) {
        if (this.fluid.isEmpty()) {
            return;
        }
        Direction front = RoomBridgeBlock.front(state);
        IFluidHandler target = level.getCapability(
                Capabilities.FluidHandler.BLOCK,
                this.worldPosition.relative(front),
                front.getOpposite()
        );
        if (target == null) {
            return;
        }
        FluidStack offered = this.fluid.copy();
        int accepted = target.fill(offered, IFluidHandler.FluidAction.SIMULATE);
        if (accepted <= 0) {
            return;
        }
        int moved = target.fill(offered.copyWithAmount(accepted), IFluidHandler.FluidAction.EXECUTE);
        if (moved > 0) {
            this.fluid.shrink(moved);
            if (this.fluid.isEmpty()) {
                this.fluid = FluidStack.EMPTY;
            }
            this.setChanged();
        }
    }

    private int capabilityCapacity() {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, this.capacityMb()));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.fluid = FluidStack.EMPTY;
        this.outputFilter = Fluids.EMPTY;
        ResourceLocation filterId = ResourceLocation.tryParse(tag.getString(FILTER_FLUID_TAG));
        if (filterId != null) {
            this.outputFilter = BuiltInRegistries.FLUID.getOptional(filterId).orElse(Fluids.EMPTY);
        }
        ResourceLocation id = ResourceLocation.tryParse(tag.getString(FLUID_TAG));
        if (id == null) {
            return;
        }
        Fluid loaded = BuiltInRegistries.FLUID.getOptional(id).orElse(Fluids.EMPTY);
        int amount = Math.max(0, Math.min(this.capabilityCapacity(), tag.getInt(AMOUNT_TAG)));
        if (loaded != Fluids.EMPTY && amount > 0) {
            this.fluid = new FluidStack(loaded, amount);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!this.fluid.isEmpty()) {
            tag.putString(FLUID_TAG, BuiltInRegistries.FLUID.getKey(this.fluid.getFluid()).toString());
            tag.putInt(AMOUNT_TAG, this.fluid.getAmount());
        }
        if (this.role() == PartRole.FLUID_OUTPUT && this.outputFilter != Fluids.EMPTY) {
            tag.putString(
                    FILTER_FLUID_TAG,
                    BuiltInRegistries.FLUID.getKey(this.outputFilter).toString()
            );
        }
    }

    private final class HatchTank implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return tank == 0 ? FluidHatchBlockEntity.this.fluid.copy() : FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return tank == 0 ? FluidHatchBlockEntity.this.capabilityCapacity() : 0;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            if (tank != 0 || stack.isEmpty()) {
                return false;
            }
            Fluid filter = FluidHatchBlockEntity.this.outputFilter();
            return filter == Fluids.EMPTY || stack.is(filter);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (resource.isEmpty() || !this.isFluidValid(0, resource)) {
                return 0;
            }
            FluidStack stored = FluidHatchBlockEntity.this.fluid;
            if (!stored.isEmpty() && !stored.is(resource.getFluid())) {
                return 0;
            }
            int space = this.getTankCapacity(0) - (stored.isEmpty() ? 0 : stored.getAmount());
            int filled = Math.min(space, resource.getAmount());
            if (filled <= 0) {
                return 0;
            }
            if (action.execute()) {
                if (stored.isEmpty()) {
                    FluidHatchBlockEntity.this.fluid = resource.copyWithAmount(filled);
                } else {
                    stored.grow(filled);
                }
                FluidHatchBlockEntity.this.setChanged();
            }
            return filled;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            FluidStack stored = FluidHatchBlockEntity.this.fluid;
            if (resource.isEmpty() || stored.isEmpty() || !stored.is(resource.getFluid())) {
                return FluidStack.EMPTY;
            }
            return this.drain(resource.getAmount(), action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            FluidStack stored = FluidHatchBlockEntity.this.fluid;
            if (maxDrain <= 0 || stored.isEmpty()) {
                return FluidStack.EMPTY;
            }
            int drained = Math.min(maxDrain, stored.getAmount());
            FluidStack result = stored.copyWithAmount(drained);
            if (action.execute()) {
                stored.shrink(drained);
                if (stored.isEmpty()) {
                    FluidHatchBlockEntity.this.fluid = FluidStack.EMPTY;
                }
                FluidHatchBlockEntity.this.setChanged();
            }
            return result;
        }
    }

    private final class SidedTank implements IFluidHandler {
        @Nullable
        private final Direction side;

        private SidedTank(@Nullable Direction side) {
            this.side = side;
        }

        @Override
        public int getTanks() {
            return FluidHatchBlockEntity.this.fluidHandler.getTanks();
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return FluidHatchBlockEntity.this.fluidHandler.getFluidInTank(tank);
        }

        @Override
        public int getTankCapacity(int tank) {
            return FluidHatchBlockEntity.this.fluidHandler.getTankCapacity(tank);
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return this.canFill() && FluidHatchBlockEntity.this.fluidHandler.isFluidValid(tank, stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return this.canFill() ? FluidHatchBlockEntity.this.fluidHandler.fill(resource, action) : 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return this.canDrain()
                    ? FluidHatchBlockEntity.this.fluidHandler.drain(resource, action)
                    : FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return this.canDrain()
                    ? FluidHatchBlockEntity.this.fluidHandler.drain(maxDrain, action)
                    : FluidStack.EMPTY;
        }

        private boolean canFill() {
            BlockState state = FluidHatchBlockEntity.this.getBlockState();
            if (state.getBlock() instanceof RoomBridgeBlock) {
                return this.side == null || this.side != RoomBridgeBlock.front(state);
            }
            return FluidHatchBlockEntity.this.role() != PartRole.FLUID_OUTPUT;
        }

        private boolean canDrain() {
            BlockState state = FluidHatchBlockEntity.this.getBlockState();
            if (state.getBlock() instanceof RoomBridgeBlock) {
                return this.side == null || this.side == RoomBridgeBlock.front(state);
            }
            return FluidHatchBlockEntity.this.role() == PartRole.FLUID_OUTPUT;
        }
    }

    @Override
    public BlockPos partPos() {
        return this.worldPosition;
    }
}
