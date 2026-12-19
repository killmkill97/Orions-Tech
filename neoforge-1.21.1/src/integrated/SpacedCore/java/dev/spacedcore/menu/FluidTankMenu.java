package dev.spacedcore.menu;

import dev.spacedcore.block.entity.FluidTankBlockEntity;
import dev.spacedcore.registry.NFContent;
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
import org.jetbrains.annotations.Nullable;

/** Menu for the single-block fluid tank.  Fluid transfer deliberately uses the carried bucket. */
public final class FluidTankMenu extends AbstractContainerMenu {
    public static final int BUTTON_TANK_CLICK = 0;
    public static final int BUTTON_CLEAR_FILTER = 1;
    public static final int BUTTON_SET_FILTER_BASE = 1_000;
    public static final int DATA_FLUID_ID = 0;
    public static final int DATA_FLUID_AMOUNT = 1;
    public static final int DATA_FILTER_ID = 2;
    public static final int DATA_CAPACITY = 3;
    public static final int DATA_FLUID_AMOUNT_HIGH = 4;
    public static final int DATA_CAPACITY_HIGH = 5;
    public static final int DATA_COUNT = 6;
    private static final int PLAYER_INVENTORY_X = 8;
    private static final int PLAYER_INVENTORY_Y = 104;

    @Nullable private final FluidTankBlockEntity tank;
    private final ContainerData data;

    public FluidTankMenu(int id, Inventory inventory) { this(id, inventory, new SimpleContainerData(DATA_COUNT), null); }
    public FluidTankMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) { this(id, inventory); }
    public FluidTankMenu(int id, Inventory inventory, FluidTankBlockEntity tank) { this(id, inventory, tank.menuData(), tank); }

    private FluidTankMenu(int id, Inventory inventory, ContainerData data, @Nullable FluidTankBlockEntity tank) {
        super(NFContent.FLUID_TANK_MENU.get(), id);
        this.tank = tank;
        this.data = data;
        checkContainerDataCount(data, DATA_COUNT);
        addDataSlots(data);
        addPlayerInventory(inventory);
    }

    @Override
    public boolean stillValid(Player player) {
        if (tank == null || tank.getLevel() == null) return true;
        BlockPos pos = tank.getBlockPos();
        return !tank.isRemoved() && player.distanceToSqr(pos.getX() + .5D, pos.getY() + .5D, pos.getZ() + .5D) <= 64.0D;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (tank == null) return false;
        if (id == BUTTON_TANK_CLICK) return MenuFluidTransfer.interactCarried(this, player, tank.getFluidHandler());
        if (id == BUTTON_CLEAR_FILTER) return tank.setFilter(Fluids.EMPTY);
        if (id >= BUTTON_SET_FILTER_BASE) {
            Fluid filter = BuiltInRegistries.FLUID.byId(id - BUTTON_SET_FILTER_BASE);
            return filter != Fluids.EMPTY && tank.setFilter(filter);
        }
        return false;
    }

    public FluidStack fluidStack() {
        Fluid fluid = NFContent.clientFluidById(data.get(DATA_FLUID_ID));
        int amount = combine(data.get(DATA_FLUID_AMOUNT), data.get(DATA_FLUID_AMOUNT_HIGH));
        return fluid == Fluids.EMPTY || amount <= 0 ? FluidStack.EMPTY : new FluidStack(fluid, amount);
    }
    public int capacity() { return Math.max(FluidTankBlockEntity.CAPACITY_MB, combine(data.get(DATA_CAPACITY), data.get(DATA_CAPACITY_HIGH))); }
    public FluidStack filterStack() {
        Fluid fluid = NFContent.clientFluidById(data.get(DATA_FILTER_ID));
        return fluid == Fluids.EMPTY ? FluidStack.EMPTY : new FluidStack(fluid, 1);
    }
    public static int setFilterButtonId(Fluid fluid) { return BUTTON_SET_FILTER_BASE + BuiltInRegistries.FLUID.getId(fluid); }

    private static int combine(int low, int high) {
        return (low & 0xFFFF) | ((high & 0xFFFF) << 16);
    }

    private void addPlayerInventory(Inventory inventory) {
        for (int row = 0; row < 3; row++) for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column + row * 9 + 9, PLAYER_INVENTORY_X + column * 18, PLAYER_INVENTORY_Y + row * 18));
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, PLAYER_INVENTORY_X + column * 18, PLAYER_INVENTORY_Y + 58));
        }
    }
}
