package dev.spacedcore.block.entity;

import dev.spacedcore.block.CreativeFluidTankBlock;
import dev.spacedcore.block.FluidSideMode;
import dev.spacedcore.menu.CreativeFluidTankMenu;
import dev.spacedcore.registry.NFContent;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.IMenuProviderExtension;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

/** Side-configurable creative tank used to test SpacedCore fluid pipes. */
public final class CreativeFluidTankBlockEntity extends BlockEntity implements MenuProvider, IMenuProviderExtension {
    private static final String SELECTED_FLUID_TAG = "SelectedFluid";

    private Fluid selectedFluid = Fluids.WATER;
    private final ContainerData menuData = new ContainerData() {
        @Override
        public int get(int index) {
            return index == CreativeFluidTankMenu.DATA_SELECTED_FLUID_ID
                    ? BuiltInRegistries.FLUID.getId(CreativeFluidTankBlockEntity.this.selectedFluid)
                    : 0;
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return 1;
        }
    };

    public CreativeFluidTankBlockEntity(BlockPos pos, BlockState state) {
        super(NFContent.CREATIVE_FLUID_TANK_BLOCK_ENTITY.get(), pos, state);
    }

    public IFluidHandler getFluidHandler(@Nullable Direction side) {
        return new CreativeTankHandler(side);
    }

    public void setSelectedFluid(Fluid fluid) {
        if (fluid == Fluids.EMPTY) {
            return;
        }
        this.selectedFluid = fluid;
        this.setChanged();
        if (this.level != null) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
        }
    }

    public ContainerData menuData() {
        return this.menuData;
    }

    public Fluid selectedFluid() {
        return this.selectedFluid;
    }

    public Component selectedFluidName() {
        ItemStack bucket = this.selectedBucket();
        if (!bucket.isEmpty()) {
            return bucket.getHoverName();
        }
        return Component.translatable(BuiltInRegistries.FLUID.getKey(this.selectedFluid).toLanguageKey("fluid"));
    }

    public ItemStack selectedBucket() {
        if (this.selectedFluid == Fluids.EMPTY || this.selectedFluid.getBucket() == Items.AIR) {
            return ItemStack.EMPTY;
        }
        return new ItemStack(this.selectedFluid.getBucket());
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.spaced_core.creative_fluid_tank");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new CreativeFluidTankMenu(containerId, inventory, this);
    }

    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
        buffer.writeVarInt(BuiltInRegistries.FLUID.getId(this.selectedFluid));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ResourceLocation id = ResourceLocation.tryParse(tag.getString(SELECTED_FLUID_TAG));
        if (id == null) {
            this.selectedFluid = Fluids.WATER;
            return;
        }
        this.selectedFluid = BuiltInRegistries.FLUID.getOptional(id).orElse(Fluids.WATER);
        if (this.selectedFluid == Fluids.EMPTY) {
            this.selectedFluid = Fluids.WATER;
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString(SELECTED_FLUID_TAG, BuiltInRegistries.FLUID.getKey(this.selectedFluid).toString());
    }

    private FluidSideMode sideMode(@Nullable Direction side) {
        if (side == null || !(this.getBlockState().getBlock() instanceof CreativeFluidTankBlock)) {
            return FluidSideMode.OUTPUT;
        }
        return CreativeFluidTankBlock.getMode(this.getBlockState(), side);
    }

    private final class CreativeTankHandler implements IFluidHandler {
        @Nullable
        private final Direction side;

        private CreativeTankHandler(@Nullable Direction side) {
            this.side = side;
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            if (tank != 0 || CreativeFluidTankBlockEntity.this.selectedFluid == Fluids.EMPTY) {
                return FluidStack.EMPTY;
            }
            return new FluidStack(CreativeFluidTankBlockEntity.this.selectedFluid, Integer.MAX_VALUE);
        }

        @Override
        public int getTankCapacity(int tank) {
            return tank == 0 ? Integer.MAX_VALUE : 0;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return false;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            if (resource.isEmpty()
                    || CreativeFluidTankBlockEntity.this.selectedFluid == Fluids.EMPTY
                    || !resource.is(CreativeFluidTankBlockEntity.this.selectedFluid)) {
                return FluidStack.EMPTY;
            }
            return this.drain(resource.getAmount(), action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            if (maxDrain <= 0
                    || CreativeFluidTankBlockEntity.this.selectedFluid == Fluids.EMPTY
                    || CreativeFluidTankBlockEntity.this.sideMode(this.side) != FluidSideMode.OUTPUT) {
                return FluidStack.EMPTY;
            }
            return new FluidStack(CreativeFluidTankBlockEntity.this.selectedFluid, maxDrain);
        }
    }
}
