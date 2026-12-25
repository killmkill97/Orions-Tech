package dev.spacedcore.rocket;

import dev.spacedcore.block.entity.RocketItemLoaderBlockEntity;
import dev.spacedcore.registry.NFContent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class RocketItemLoaderMenu extends AbstractContainerMenu {
    public static final int DATA_LOADING = 0;
    public static final int DATA_TARGET = 1;
    public static final int DATA_COUNT = 2;
    private static final int CARGO_COLUMNS = 9;
    private static final int CARGO_START_Y = 28;
    private static final int SLOT_SIZE = 18;

    private final RocketItemLoaderBlockEntity loader;
    private final Container cargo;
    private final int cargoSlotCount;
    private final int cargoRows;
    private final int playerInventoryStartY;
    private final ContainerData data;

    public RocketItemLoaderMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, inventory, readClientData(buffer));
    }

    public RocketItemLoaderMenu(int id, Inventory inventory, RocketItemLoaderBlockEntity loader) {
        this(id, inventory, loader, loader.cargoSlotCount(), loader.loading(), loader.hasTargetRocket());
    }

    private RocketItemLoaderMenu(int id, Inventory inventory, ClientData clientData) {
        this(
                id,
                inventory,
                inventory.player.level().getBlockEntity(clientData.pos()) instanceof RocketItemLoaderBlockEntity blockEntity
                        ? blockEntity
                        : null,
                clientData.slotCount(),
                clientData.loading(),
                clientData.target()
        );
    }

    private RocketItemLoaderMenu(
            int id,
            Inventory inventory,
            @Nullable RocketItemLoaderBlockEntity loader,
            int cargoSlotCount,
            boolean initialLoading,
            boolean initialTarget
    ) {
        super(NFContent.ROCKET_ITEM_LOADER_MENU.get(), id);
        this.loader = loader;
        this.cargoSlotCount = Math.max(0, cargoSlotCount);
        this.cargoRows = Math.max(1, (this.cargoSlotCount + CARGO_COLUMNS - 1) / CARGO_COLUMNS);
        this.playerInventoryStartY = CARGO_START_Y + this.cargoRows * SLOT_SIZE + 60;
        this.cargo = loader != null && !inventory.player.level().isClientSide
                ? loader
                : new SimpleContainer(this.cargoSlotCount);
        if (loader == null || inventory.player.level().isClientSide) {
            SimpleContainerData clientData = new SimpleContainerData(DATA_COUNT);
            clientData.set(DATA_LOADING, initialLoading ? 1 : 0);
            clientData.set(DATA_TARGET, initialTarget ? 1 : 0);
            this.data = clientData;
        } else {
            this.data = new ContainerData() {
                @Override
                public int get(int index) {
                    return switch (index) {
                        case DATA_LOADING -> loader.loading() ? 1 : 0;
                        case DATA_TARGET -> loader.hasTargetRocket() ? 1 : 0;
                        default -> 0;
                    };
                }

                @Override
                public void set(int index, int value) {
                }

                @Override
                public int getCount() {
                    return DATA_COUNT;
                }
            };
        }
        addDataSlots(data);

        int startX = (176 - Math.min(CARGO_COLUMNS, cargoSlotCount) * SLOT_SIZE) / 2 + 1;
        for (int slot = 0; slot < this.cargoSlotCount; slot++) {
            int row = slot / CARGO_COLUMNS;
            int column = slot % CARGO_COLUMNS;
            addSlot(new Slot(cargo, slot, startX + column * SLOT_SIZE, CARGO_START_Y + row * SLOT_SIZE) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return loading() && hasTarget() && super.mayPlace(stack);
                }

                @Override
                public boolean mayPickup(Player player) {
                    return !loading() && super.mayPickup(player);
                }
            });
        }
        addPlayerInventory(inventory);
        cargo.startOpen(inventory.player);
    }

    private static ClientData readClientData(RegistryFriendlyByteBuf buffer) {
        return new ClientData(buffer.readBlockPos(), buffer.readVarInt(), buffer.readBoolean(), buffer.readBoolean());
    }

    public boolean loading() {
        return data.get(DATA_LOADING) == 1;
    }

    public boolean hasTarget() {
        return data.get(DATA_TARGET) == 1;
    }

    public int cargoSlotCount() {
        return cargoSlotCount;
    }

    public int playerInventoryStartY() {
        return playerInventoryStartY;
    }

    public int imageHeight() {
        return playerInventoryStartY + 83;
    }

    @Override
    public boolean stillValid(Player player) {
        return loader == null ? player.level().isClientSide : loader.stillValid(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack original = slot.getItem().copy();
        ItemStack moving = slot.getItem();
        int playerStart = cargoSlotCount;
        int playerEnd = playerStart + 36;
        if (index < playerStart) {
            if (loading() || !moveItemStackTo(moving, playerStart, playerEnd, true)) return ItemStack.EMPTY;
        } else {
            if (!loading() || !moveItemStackTo(moving, 0, playerStart, false)) return ItemStack.EMPTY;
        }
        if (moving.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return original;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        cargo.stopOpen(player);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id != 0 || player.isSpectator() || loader == null || !stillValid(player)) return false;
        return loader.toggleLoadingMode();
    }

    private void addPlayerInventory(Inventory inventory) {
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(
                        inventory,
                        column + row * 9 + 9,
                        8 + column * SLOT_SIZE,
                        playerInventoryStartY + row * SLOT_SIZE
                ));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(
                    inventory,
                    column,
                    8 + column * SLOT_SIZE,
                    playerInventoryStartY + 58
            ));
        }
    }

    private record ClientData(BlockPos pos, int slotCount, boolean loading, boolean target) {
    }
}
