package dev.kmutliblock.menu;

import dev.kmutliblock.block.entity.ParallelHatchBlockEntity;
import dev.kmutliblock.registry.ApiContent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class ParallelHatchMenu extends AbstractContainerMenu {
    public static final int DATA_CONFIGURED_CORES = 0;
    public static final int DATA_MAX_CORES = 1;
    public static final int DATA_COUNT = 2;

    public static final int BUTTON_DECREASE = 0;
    public static final int BUTTON_INCREASE = 1;
    public static final int BUTTON_SET_BASE = 10_000_000;

    private final ContainerData data;
    @Nullable
    private final ParallelHatchBlockEntity hatch;

    public ParallelHatchMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, new SimpleContainerData(DATA_COUNT), null);
    }

    public ParallelHatchMenu(int containerId, Inventory inventory, ParallelHatchBlockEntity hatch) {
        this(containerId, inventory, hatch.createMenuData(), hatch);
    }

    private ParallelHatchMenu(
            int containerId,
            Inventory inventory,
            ContainerData data,
            @Nullable ParallelHatchBlockEntity hatch
    ) {
        super(ApiContent.PARALLEL_HATCH_MENU.get(), containerId);
        this.data = data;
        this.hatch = hatch;
        checkContainerDataCount(data, DATA_COUNT);
        this.addDataSlots(data);
    }

    @Override
    public boolean stillValid(Player player) {
        if (this.hatch == null || this.hatch.getLevel() == null) {
            return true;
        }
        BlockPos pos = this.hatch.getBlockPos();
        return !this.hatch.isRemoved()
                && player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (this.hatch == null) {
            return false;
        }
        if (id == BUTTON_DECREASE) {
            this.hatch.setConfiguredCores(this.hatch.configuredCores() - 1);
            return true;
        }
        if (id == BUTTON_INCREASE) {
            this.hatch.setConfiguredCores(this.hatch.configuredCores() + 1);
            return true;
        }
        if (id >= BUTTON_SET_BASE) {
            this.hatch.setConfiguredCores(id - BUTTON_SET_BASE);
            return true;
        }
        return false;
    }

    public int configuredCores() {
        return Math.max(1, this.data.get(DATA_CONFIGURED_CORES));
    }

    public int maxCores() {
        return Math.max(1, this.data.get(DATA_MAX_CORES));
    }
}
