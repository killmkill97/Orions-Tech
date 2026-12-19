package dev.spacedcore.menu;

import dev.spacedcore.block.entity.CreativeFluidTankBlockEntity;
import dev.spacedcore.registry.NFContent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

public final class CreativeFluidTankMenu extends AbstractContainerMenu {
    public static final int BUTTON_SELECT_FLUID_BASE = 10_000;
    public static final int DATA_SELECTED_FLUID_ID = 0;
    private static final int DATA_COUNT = 1;

    @Nullable
    private final CreativeFluidTankBlockEntity tank;
    private final ContainerData data;

    public CreativeFluidTankMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, null, new SimpleContainerData(DATA_COUNT));
    }

    public CreativeFluidTankMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, inventory, null, clientData(buffer));
    }

    public CreativeFluidTankMenu(int containerId, Inventory inventory, CreativeFluidTankBlockEntity tank) {
        this(containerId, inventory, tank, tank.menuData());
    }

    private CreativeFluidTankMenu(
            int containerId,
            Inventory inventory,
            @Nullable CreativeFluidTankBlockEntity tank,
            ContainerData data
    ) {
        super(NFContent.CREATIVE_FLUID_TANK_MENU.get(), containerId);
        this.tank = tank;
        this.data = data;
        checkContainerDataCount(data, DATA_COUNT);
        this.addDataSlots(data);
    }

    @Override
    public boolean stillValid(Player player) {
        if (this.tank == null || this.tank.getLevel() == null) {
            return true;
        }
        BlockPos pos = this.tank.getBlockPos();
        return !this.tank.isRemoved()
                && player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (this.tank == null || id < BUTTON_SELECT_FLUID_BASE) {
            return false;
        }
        Fluid fluid = BuiltInRegistries.FLUID.byId(id - BUTTON_SELECT_FLUID_BASE);
        if (fluid == null || fluid == Fluids.EMPTY) {
            return false;
        }
        this.tank.setSelectedFluid(fluid);
        return true;
    }

    public Fluid selectedFluid() {
        Fluid fluid = BuiltInRegistries.FLUID.byId(this.data.get(DATA_SELECTED_FLUID_ID));
        return fluid == null ? Fluids.EMPTY : fluid;
    }

    private static ContainerData clientData(RegistryFriendlyByteBuf buffer) {
        SimpleContainerData data = new SimpleContainerData(DATA_COUNT);
        data.set(DATA_SELECTED_FLUID_ID, buffer.readVarInt());
        return data;
    }
}
