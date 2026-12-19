package dev.oriontech.neoforge.menu;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.registry.ModMenus;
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

/** 재료 3칸, 출력 1칸 및 플레이어 인벤토리를 제공한다. */
public final class SteamFurnaceMenu extends AbstractContainerMenu {
    private final Container machineInventory;
    private final ContainerData data;
    private final BlockPos controllerPos;

    public SteamFurnaceMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf buffer) {
        this(containerId, playerInventory, readClientInit(playerInventory, buffer));
    }

    private static ClientInit readClientInit(Inventory playerInventory, RegistryFriendlyByteBuf buffer) {
        BlockPos pos = buffer.readBlockPos();
        return new ClientInit(pos, playerInventory.player.level().getBlockEntity(pos));
    }

    private SteamFurnaceMenu(int containerId, Inventory playerInventory, ClientInit clientInit) {
        this(containerId, playerInventory, clientInit.pos(), clientInit.blockEntity());
    }

    public SteamFurnaceMenu(int containerId, Inventory playerInventory, BlockPos pos,
                            net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        this(containerId, playerInventory, pos,
                blockEntity instanceof ApiMachineControllerBlockEntity controller ? controller : null);
    }

    private SteamFurnaceMenu(int containerId, Inventory playerInventory, BlockPos pos,
                             ApiMachineControllerBlockEntity controller) {
        super(ModMenus.STEAM_FURNACE.get(), containerId);
        this.controllerPos = pos;
        this.machineInventory = controller == null || playerInventory.player.level().isClientSide
                ? SteamFurnaceInventory.clientContainer()
                : new SteamFurnaceInventory(controller);
        this.data = controller == null || playerInventory.player.level().isClientSide
                ? new SimpleContainerData(5) : new FurnaceMenuData(controller);

        for (int slot = 0; slot < 4; slot++) {
            boolean outputSlot = slot >= 3;
            int x = outputSlot ? 176 : 26 + slot * 18;
            int y = 49;
            addSlot(new Slot(machineInventory, slot, x, y) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return !outputSlot;
                }
            });
        }

        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(playerInventory, column + row * 9 + 9,
                        38 + column * 18, 143 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(playerInventory, column, 38 + column * 18, 201));
        }
        addDataSlots(data);
    }

    public boolean isFormed() {
        return data.get(0) != 0;
    }

    public dev.oriontech.neoforge.multiblock.SteamFurnaceRuntime.MachineStatus machineStatus() {
        int id = data.get(3);
        var statuses = dev.oriontech.neoforge.multiblock.SteamFurnaceRuntime.MachineStatus.values();
        return id >= 0 && id < statuses.length ? statuses[id]
                : dev.oriontech.neoforge.multiblock.SteamFurnaceRuntime.MachineStatus.IDLE;
    }

    public dev.oriontech.neoforge.multiblock.SteamFurnaceRuntime.StopReason stopReason() {
        int id = data.get(4);
        var reasons = dev.oriontech.neoforge.multiblock.SteamFurnaceRuntime.StopReason.values();
        return id >= 0 && id < reasons.length ? reasons[id]
                : dev.oriontech.neoforge.multiblock.SteamFurnaceRuntime.StopReason.NONE;
    }

    @Override
    public void broadcastChanges() {
        if (machineInventory instanceof SteamFurnaceInventory inventory) inventory.refresh();
        super.broadcastChanges();
    }

    public int progress() {
        return data.get(1);
    }

    public int duration() {
        return data.get(2);
    }

    @Override
    public boolean stillValid(Player player) {
        return player.level().getBlockEntity(controllerPos) instanceof ApiMachineControllerBlockEntity
                && player.distanceToSqr(controllerPos.getX() + 0.5, controllerPos.getY() + 0.5,
                controllerPos.getZ() + 0.5) < 64.0;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotIndex) {
        if (slotIndex < 0 || slotIndex >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(slotIndex);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack source = slot.getItem();
        ItemStack original = source.copy();
        if (slotIndex < 4) {
            if (!moveItemStackTo(source, 4, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(source, 0, 3, false)) {
            return ItemStack.EMPTY;
        }
        if (source.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, source);
        return original;
    }

    private record ClientInit(BlockPos pos, net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
    }

    private static final class FurnaceMenuData implements ContainerData {
        private final ApiMachineControllerBlockEntity controller;
        private long cachedGameTime = Long.MIN_VALUE;
        private dev.oriontech.neoforge.multiblock.SteamFurnaceRuntime.DisplayState cachedState;

        private FurnaceMenuData(ApiMachineControllerBlockEntity controller) {
            this.controller = controller;
        }

        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> controller.isFormed() ? 1 : 0;
                case 1 -> dev.oriontech.neoforge.multiblock.SteamFurnaceRuntime.displayProgress(controller);
                case 2 -> dev.oriontech.neoforge.multiblock.SteamFurnaceRuntime.displayDuration(controller);
                case 3 -> state().status().ordinal();
                case 4 -> state().reason().ordinal();
                default -> 0;
            };
        }

        private dev.oriontech.neoforge.multiblock.SteamFurnaceRuntime.DisplayState state() {
            long gameTime = controller.getLevel() == null ? Long.MIN_VALUE : controller.getLevel().getGameTime();
            if (cachedState == null || cachedGameTime != gameTime) {
                cachedState = dev.oriontech.neoforge.multiblock.SteamFurnaceRuntime.displayState(controller);
                cachedGameTime = gameTime;
            }
            return cachedState;
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return 5;
        }
    }
}
