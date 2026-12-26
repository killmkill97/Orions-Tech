package dev.spacedcore.rocket;

import dev.spacedcore.menu.MenuFluidTransfer;
import dev.spacedcore.registry.NFContent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

public final class RocketFluidLoaderMenu extends AbstractContainerMenu {
    public static final int TOGGLE_MODE = 0, TRANSFER = 1;
    public static final int INVENTORY_Y = 128;
    private static final int MODE = 0, KIND = 1, FLUID = 2, AMOUNT = 3, STATUS = 4, DOCKED = 5, ENERGY = 6, CAPACITY = 10, COUNT = 14;
    private final RocketFacilityBlockEntity loader;
    private final ContainerData data;

    public RocketFluidLoaderMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    public RocketFluidLoaderMenu(int id, Inventory inventory, RocketFacilityBlockEntity loader) {
        super(NFContent.ROCKET_FLUID_LOADER_MENU.get(), id);
        this.loader = loader;
        data = loader == null ? new SimpleContainerData(COUNT) : new ContainerData() {
            @Override public int get(int index) {
                return switch (index) {
                    case MODE -> loader.loading() ? 1 : 0;
                    case KIND -> loader instanceof RocketEnergyLoader ? 2 : loader.fluidLoader() ? 1 : loader.oxidizerLoader() ? 3 : 0;
                    case FLUID -> NFContent.clientFluidId(loader.storedFluid());
                    case AMOUNT -> loader.storedFuel();
                    case STATUS -> loader.status().ordinal();
                    case DOCKED -> loader.hasDockedRocket() ? 1 : 0;
                    default -> {
                        var ship = loader.docked();
                        if (ship == null || !(loader instanceof RocketEnergyLoader)) yield 0;
                        long value = index >= CAPACITY ? ship.freight.capacity() : ship.freight.energy();
                        yield (int) (value >>> (16 * ((index - ENERGY) % 4))) & 65535;
                    }
                };
            }

            @Override public void set(int index, int value) {}
            @Override public int getCount() { return COUNT; }
        };
        addDataSlots(data);
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, 9 + row * 9 + column, 8 + column * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 8 + column * 18, INVENTORY_Y + 58));
        }
    }

    public boolean loading() { return data.get(MODE) == 1; }
    public boolean fluidLoader() { return data.get(KIND) == 1; }
    public boolean oxidizerLoader() { return data.get(KIND) == 3; }
    public boolean energyLoader() { return data.get(KIND) == 2; }
    public long energy(boolean capacity) {
        long value = 0;
        for (int i = 3; i >= 0; i--) value = (value << 16) | (data.get((capacity ? CAPACITY : ENERGY) + i) & 65535L);
        return value;
    }
    public boolean docked() { return data.get(DOCKED) == 1; }
    public RocketStructure.Status status() {
        var values = RocketStructure.Status.values();
        return values[Math.clamp(data.get(STATUS), 0, values.length - 1)];
    }

    public FluidStack fluid() {
        var fluid = NFContent.clientFluidById(data.get(FLUID));
        // Container data travels as signed shorts. A full loader holds 64,000 mB.
        int amount = data.get(AMOUNT) & 0xFFFF;
        return fluid == Fluids.EMPTY || amount == 0 ? FluidStack.EMPTY : new FluidStack(fluid, amount);
    }

    @Override public boolean stillValid(Player player) {
        return loader == null ? player.level().isClientSide
                : loader.loader() && !loader.isRemoved() && player.level() == loader.getLevel()
                && player.distanceToSqr(loader.getBlockPos().getCenter()) <= 64;
    }

    @Override public boolean clickMenuButton(Player player, int id) {
        if (loader == null || player.isSpectator() || !stillValid(player)) return false;
        if (id == TRANSFER) return !(loader instanceof RocketEnergyLoader) && MenuFluidTransfer.interactCarried(this, player, loader.fluidHandler());
        if (id != TOGGLE_MODE || !loader.toggleLoadingMode()) return false;
        broadcastChanges();
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (player.isSpectator() || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = getSlot(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (!moveItemStackTo(stack, index < 27 ? 27 : 0, index < 27 ? 36 : 27, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }
}
