package dev.kmutliblock.menu;

import dev.oriontech.neoforge.hatch.HatchAutomation;

import dev.kmutliblock.block.entity.FluidHatchBlockEntity;
import dev.oriontech.neoforge.tank.FluidTankItemTransfer;
import dev.kmutliblock.registry.ApiContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

public final class FluidHatchMenu extends AbstractContainerMenu implements HatchAutomation.Menu {
    private final HatchAutomation automation;
    @Override public HatchAutomation automation() { return automation; }

    private static final long FALLBACK_CAPACITY_MB = 8_000L;
    public static final int BUTTON_TANK_CLICK = 0;
    public static final int BUTTON_CLEAR_FILTER = 1;
    public static final int BUTTON_SAMPLE_FILTER = 2;
    public static final int BUTTON_SET_FILTER_BASE = 1_000;
    public static final int DATA_FLUID_ID = 0;
    public static final int DATA_FLUID_AMOUNT = 1;
    public static final int DATA_FILTER_FLUID_ID = 2;
    public static final int DATA_COUNT = 3;
    private static final int PLAYER_INVENTORY_X = 8;
    private static final int PLAYER_INVENTORY_Y = 104;

    @Nullable
    private final FluidHatchBlockEntity fluidHatch;
    private final long capacityMb;
    private final boolean outputHatch;
    private final ContainerData data;

    public FluidHatchMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, FALLBACK_CAPACITY_MB, false, new SimpleContainerData(DATA_COUNT), null);
    }

    public FluidHatchMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf data) {
        this(containerId, inventory, data.readLong(), data.readBoolean(), new SimpleContainerData(DATA_COUNT), null);
    }

    public FluidHatchMenu(int containerId, Inventory inventory, FluidHatchBlockEntity fluidHatch) {
        this(
                containerId,
                inventory,
                fluidHatch.capacityMb(),
                fluidHatch.role() == dev.kmutliblock.multiblock.PartRole.FLUID_OUTPUT,
                fluidHatch.menuData(),
                fluidHatch
        );
    }

    private FluidHatchMenu(
            int containerId,
            Inventory inventory,
            long capacityMb,
            boolean outputHatch,
            ContainerData data,
            @Nullable FluidHatchBlockEntity fluidHatch
    ) {
        super(ApiContent.FLUID_HATCH_MENU.get(), containerId);
        this.fluidHatch = fluidHatch;
        this.automation = new HatchAutomation(fluidHatch);
        this.addDataSlot(automation);
        this.capacityMb = Math.max(0L, capacityMb);
        this.outputHatch = outputHatch;
        this.data = data;
        checkContainerDataCount(data, DATA_COUNT);
        this.addDataSlots(data);
        this.addPlayerInventory(inventory);
    }

    @Override
    public boolean stillValid(Player player) {
        if (this.fluidHatch == null || this.fluidHatch.getLevel() == null) {
            return true;
        }
        BlockPos pos = this.fluidHatch.getBlockPos();
        return !this.fluidHatch.isRemoved()
                && player.distanceToSqr(
                pos.getX() + 0.5D,
                pos.getY() + 0.5D,
                pos.getZ() + 0.5D
        ) <= 64.0D;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == HatchAutomation.BUTTON) return stillValid(player) && automation.toggle();
        if (id == BUTTON_TANK_CLICK && this.fluidHatch != null && this.stillValid(player)) {
            boolean changed = FluidTankItemTransfer.interact(this, player, this.fluidHatch.getFluidHandler());
            if (changed) this.broadcastChanges();
            return changed;
        }
        if (this.fluidHatch == null || !this.outputHatch || !this.stillValid(player)) return false;
        if (id == BUTTON_SAMPLE_FILTER) {
            ItemStack carried = this.getCarried();
            FluidStack sample = carried.isEmpty() ? this.fluidHatch.storedFluid()
                    : FluidUtil.getFluidContained(carried).orElse(FluidStack.EMPTY);
            return !sample.isEmpty() && this.fluidHatch.setOutputFilter(sample.getFluid());
        }
        if (id == BUTTON_CLEAR_FILTER) {
            return this.fluidHatch.setOutputFilter(Fluids.EMPTY);
        }
        if (id >= BUTTON_SET_FILTER_BASE) {
            Fluid filter = BuiltInRegistries.FLUID.byId(id - BUTTON_SET_FILTER_BASE);
            return filter != null && filter != Fluids.EMPTY && this.fluidHatch.setOutputFilter(filter);
        }
        return false;
    }

    public long capacityMb() {
        return this.capacityMb;
    }

    public FluidStack fluidStack() {
        int amount = Math.max(0, this.data.get(DATA_FLUID_AMOUNT));
        Fluid fluid = BuiltInRegistries.FLUID.byId(this.data.get(DATA_FLUID_ID));
        if (fluid == Fluids.EMPTY || amount <= 0) {
            return FluidStack.EMPTY;
        }
        return new FluidStack(fluid, amount);
    }

    public float fillRatio() {
        if (this.capacityMb <= 0L) {
            return 0.0F;
        }
        return Math.max(0.0F, Math.min(1.0F, this.fluidStack().getAmount() / (float)this.capacityMb));
    }

    public boolean isOutputHatch() {
        return this.outputHatch;
    }

    public FluidStack filterFluidStack() {
        Fluid filter = BuiltInRegistries.FLUID.byId(this.data.get(DATA_FILTER_FLUID_ID));
        return filter == Fluids.EMPTY ? FluidStack.EMPTY : new FluidStack(filter, 1);
    }

    public static int setFilterButtonId(Fluid fluid) {
        return BUTTON_SET_FILTER_BASE + BuiltInRegistries.FLUID.getId(fluid);
    }

    private void addPlayerInventory(Inventory inventory) {
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                this.addSlot(new Slot(
                        inventory,
                        column + row * 9 + 9,
                        PLAYER_INVENTORY_X + column * 18,
                        PLAYER_INVENTORY_Y + row * 18
                ));
            }
        }
        for (int column = 0; column < 9; column++) {
            this.addSlot(new Slot(
                    inventory,
                    column,
                    PLAYER_INVENTORY_X + column * 18,
                    PLAYER_INVENTORY_Y + 58
            ));
        }
    }
}
