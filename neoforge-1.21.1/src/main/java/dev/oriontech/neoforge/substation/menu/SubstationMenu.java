package dev.oriontech.neoforge.substation.menu;

import dev.oriontech.neoforge.substation.block.entity.SubstationControllerBlockEntity;
import dev.oriontech.neoforge.substation.Substation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import org.jetbrains.annotations.Nullable;

/**
 * Menu for the substation controller.
 */
public final class SubstationMenu extends AbstractContainerMenu {
    public static final int BUTTON_TOGGLE_ENABLED = 0;
    public static final int DATA_MULTIBLOCK_FORMED = 0;
    public static final int DATA_STORED_0 = 1;
    public static final int DATA_STORED_1 = 2;
    public static final int DATA_STORED_2 = 3;
    public static final int DATA_STORED_3 = 4;
    public static final int DATA_CAPACITY_0 = 5;
    public static final int DATA_CAPACITY_1 = 6;
    public static final int DATA_CAPACITY_2 = 7;
    public static final int DATA_CAPACITY_3 = 8;
    public static final int DATA_BATTERY_COUNT = 9;
    public static final int DATA_OVER_CAPACITY = 10;
    public static final int DATA_INPUTS = 11;
    public static final int DATA_OUTPUTS = 12;
    public static final int DATA_ENABLED = 13;
    public static final int DATA_FUSE_COUNT = 14;
    public static final int DATA_LEAKAGE_0 = 15;
    public static final int DATA_LEAKAGE_1 = 16;
    public static final int DATA_LEAKAGE_2 = 17;
    public static final int DATA_LEAKAGE_3 = 18;
    public static final int DATA_TRANSFORMER = 19;
    public static final int DATA_INPUT_RATE = 20;
    public static final int DATA_OUTPUT_RATE = DATA_INPUT_RATE + 4;
    public static final int DATA_COUNT = DATA_OUTPUT_RATE + 4;

    private final ContainerData data;
    @Nullable
    private final SubstationControllerBlockEntity controller;

    public SubstationMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, new SimpleContainerData(DATA_COUNT), null);
    }

    public SubstationMenu(
            int containerId,
            Inventory inventory,
            SubstationControllerBlockEntity controller
    ) {
        this(containerId, inventory, controller.createMenuData(), controller);
    }

    private SubstationMenu(
            int containerId,
            Inventory inventory,
            ContainerData data,
            @Nullable SubstationControllerBlockEntity controller
    ) {
        super(Substation.CONTROLLER_MENU.get(), containerId);
        this.data = data;
        this.controller = controller;
        checkContainerDataCount(data, DATA_COUNT);
        this.addDataSlots(data);
    }

    @Override
    public boolean stillValid(Player player) {
        if (this.controller == null || this.controller.getLevel() == null) {
            return true;
        }

        BlockPos pos = this.controller.getBlockPos();
        return !this.controller.isRemoved()
                && player.distanceToSqr(
                pos.getX() + 0.5D,
                pos.getY() + 0.5D,
                pos.getZ() + 0.5D
        ) <= 64.0D;
    }

    @Override
    public net.minecraft.world.item.ItemStack quickMoveStack(Player player, int index) {
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_TOGGLE_ENABLED && this.controller != null && this.stillValid(player)) {
            this.controller.toggleEnabled();
            this.broadcastChanges();
            return true;
        }
        return false;
    }

    public boolean isMultiblockFormed() {
        return this.data.get(DATA_MULTIBLOCK_FORMED) != 0;
    }

    public boolean isTransformer() { return data.get(DATA_TRANSFORMER) != 0; }

    public long storedEnergy() {
        return combine(
                this.data.get(DATA_STORED_0),
                this.data.get(DATA_STORED_1),
                this.data.get(DATA_STORED_2),
                this.data.get(DATA_STORED_3)
        );
    }

    public long capacity() {
        return combine(
                this.data.get(DATA_CAPACITY_0),
                this.data.get(DATA_CAPACITY_1),
                this.data.get(DATA_CAPACITY_2),
                this.data.get(DATA_CAPACITY_3)
        );
    }

    public int batteryCount() {
        return this.data.get(DATA_BATTERY_COUNT);
    }

    public boolean isOverCapacity() {
        return this.data.get(DATA_OVER_CAPACITY) != 0;
    }

    public int inputCount() { return this.data.get(DATA_INPUTS); }
    public int outputCount() { return this.data.get(DATA_OUTPUTS); }

    public long inputPerSecond() { return readLong(DATA_INPUT_RATE); }
    public long outputPerSecond() { return readLong(DATA_OUTPUT_RATE); }

    private long readLong(int first) {
        return combine(data.get(first), data.get(first + 1), data.get(first + 2), data.get(first + 3));
    }

    public boolean isEnabled() {
        return this.data.get(DATA_ENABLED) != 0;
    }

    public int fuseCount() {
        return this.data.get(DATA_FUSE_COUNT);
    }

    public long leakage() {
        return combine(
                this.data.get(DATA_LEAKAGE_0),
                this.data.get(DATA_LEAKAGE_1),
                this.data.get(DATA_LEAKAGE_2),
                this.data.get(DATA_LEAKAGE_3)
        );
    }

    private static long combine(int part0, int part1, int part2, int part3) {
        return (part0 & 0xFFFFL)
                | ((part1 & 0xFFFFL) << 16)
                | ((part2 & 0xFFFFL) << 32)
                | ((part3 & 0xFFFFL) << 48);
    }
}
