package dev.kmutliblock.menu;

import dev.kmutliblock.block.entity.EnergyInputHatchBlockEntity;
import dev.kmutliblock.registry.ApiContent;
import dev.kmutliblock.voltage.NFVoltageTier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Read-only status menu for tiered energy input hatches and energy bridge hatches. */
public final class EnergyInputHatchMenu extends AbstractContainerMenu {
    public static final int DATA_STORED_LOW = 0;
    public static final int DATA_STORED_HIGH = 1;
    public static final int DATA_CAPACITY_LOW = 2;
    public static final int DATA_CAPACITY_HIGH = 3;
    public static final int DATA_TIER = 4;
    public static final int DATA_BRIDGE = 5;
    public static final int DATA_COUNT = 6;

    private final ContainerData data;
    @Nullable
    private final EnergyInputHatchBlockEntity hatch;

    public EnergyInputHatchMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, clientData(NFVoltageTier.LV.ordinal(), false), null);
    }

    public EnergyInputHatchMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(
                containerId,
                inventory,
                clientData(buffer.readVarInt(), buffer.readBoolean()),
                null
        );
    }

    public EnergyInputHatchMenu(int containerId, Inventory inventory, EnergyInputHatchBlockEntity hatch) {
        this(containerId, inventory, hatch.menuData(), hatch);
    }

    private EnergyInputHatchMenu(
            int containerId,
            Inventory inventory,
            ContainerData data,
            @Nullable EnergyInputHatchBlockEntity hatch
    ) {
        super(ApiContent.ENERGY_INPUT_HATCH_MENU.get(), containerId);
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

    public long storedEnergy() {
        return combine(this.data.get(DATA_STORED_LOW), this.data.get(DATA_STORED_HIGH));
    }

    public long capacity() {
        return combine(this.data.get(DATA_CAPACITY_LOW), this.data.get(DATA_CAPACITY_HIGH));
    }

    public NFVoltageTier tier() {
        int ordinal = Math.max(0, Math.min(NFVoltageTier.values().length - 1, this.data.get(DATA_TIER)));
        return NFVoltageTier.values()[ordinal];
    }

    public boolean isBridge() {
        return this.data.get(DATA_BRIDGE) != 0;
    }

    public float fillRatio() {
        long stored = this.storedEnergy();
        long capacity = this.capacity();
        if (stored <= 0L || capacity <= 0L) {
            return 0.0F;
        }
        return (float)Math.min(1.0D, (double)stored / (double)capacity);
    }

    private static ContainerData clientData(int tierOrdinal, boolean bridge) {
        SimpleContainerData data = new SimpleContainerData(DATA_COUNT);
        data.set(DATA_TIER, Math.max(0, Math.min(NFVoltageTier.values().length - 1, tierOrdinal)));
        data.set(DATA_BRIDGE, bridge ? 1 : 0);
        return data;
    }

    private static long combine(int low, int high) {
        return (Integer.toUnsignedLong(high) << 32) | Integer.toUnsignedLong(low);
    }
}
