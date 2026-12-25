package dev.oriontech.neoforge.battery;

import dev.gridengineering.energy.InternalPowerEndpoint;
import dev.gridengineering.energy.VoltageAwarePowerSink;
import dev.gridengineering.energy.VoltageLimitedPowerSink;
import dev.oriontech.neoforge.machine.MachineDestruction;
import dev.oriontech.neoforge.registry.ModTurboChargers;
import dev.oriontech.neoforge.tool.MachineWorkControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

public final class TurboChargerBlockEntity extends BlockEntity implements MenuProvider,
        InternalPowerEndpoint, VoltageAwarePowerSink, VoltageLimitedPowerSink {
    public static final int AMPS = 4;
    private final long voltage;
    private long lastCharge = Long.MIN_VALUE;
    private long used;

    private final SimpleContainer inventory = new SimpleContainer(1) {
        @Override public int getMaxStackSize() { return 1; }
        @Override public boolean canPlaceItem(int slot, ItemStack stack) { return chargeable(stack); }
        @Override public boolean stillValid(Player player) {
            return Container.stillValidBlockEntity(TurboChargerBlockEntity.this, player);
        }
    };
    private final IItemHandler automation = new InvWrapper(inventory) {
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            var stack = inventory.getItem(slot);
            if (stack.isEmpty()) return ItemStack.EMPTY;
            var storage = stack.getCapability(Capabilities.EnergyStorage.ITEM);
            if (storage != null && storage.getEnergyStored() < storage.getMaxEnergyStored()) return ItemStack.EMPTY;
            return super.extractItem(slot, amount, simulate);
        }
    };

    public TurboChargerBlockEntity(BlockPos pos, BlockState state) {
        super(ModTurboChargers.ENTITY.get(), pos, state);
        voltage = ((TurboChargerBlock) state.getBlock()).tier().voltage();
        inventory.addListener(changed -> setChanged());
    }

    static boolean chargeable(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var storage = stack.getCapability(Capabilities.EnergyStorage.ITEM);
        return storage != null && storage.canReceive() && storage.getMaxEnergyStored() > 0;
    }

    Container inventory() { return inventory; }
    public IItemHandler automation() { return automation; }
    public int powerLimit() { return (int) (voltage * AMPS); }

    @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory player, Player owner) {
        return new TurboChargerMenu(id, player, this);
    }

    @Override public long receiveInternalPower(Direction side, long amount, boolean simulate) {
        return receiveInternalPower(side, amount, voltage, simulate);
    }

    @Override public long receiveInternalPower(Direction side, long amount, long inputVoltage, boolean simulate) {
        if (!(level instanceof ServerLevel server) || isRemoved() || amount <= 0 || inputVoltage <= 0
                || inputVoltage > voltage || inventory.isEmpty() || MachineWorkControl.paused(this)) return 0;

        // All faces and sources share four amps. Account for lower voltage feeds in rated-voltage units.
        long now = server.getGameTime();
        long spent = lastCharge == now ? used : 0;
        int offer = (int) Math.min(amount, (powerLimit() - spent) * inputVoltage / voltage);
        if (offer <= 0) return 0;
        var storage = inventory.getItem(0).getCapability(Capabilities.EnergyStorage.ITEM);
        if (storage == null || !storage.canReceive()) return 0;
        int accepted = storage.receiveEnergy(offer, simulate);
        if (!simulate && accepted > 0) {
            used = spent + Math.ceilDiv(accepted * voltage, inputVoltage);
            lastCharge = now;
            setChanged();
            if (!getBlockState().getValue(BlockStateProperties.LIT)) {
                server.setBlock(worldPosition, getBlockState().setValue(BlockStateProperties.LIT, true), Block.UPDATE_CLIENTS);
                server.scheduleTick(worldPosition, getBlockState().getBlock(), 2);
            }
            dev.oriontech.neoforge.machine.MachineHazards.received(this, accepted, inputVoltage);
        }
        return accepted;
    }

    // GE pushes directly into the item. Only lit chargers need a scheduled check when power stops.
    void checkActivity(ServerLevel server) {
        if (lastCharge < server.getGameTime() - 1 || inventory.isEmpty()) {
            server.setBlock(worldPosition, getBlockState().setValue(BlockStateProperties.LIT, false), Block.UPDATE_CLIENTS);
        } else {
            server.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
        }
    }

    @Override public boolean canReceiveInternalPower(Direction side) { return !isRemoved(); }
    @Override public boolean canExtractInternalPower(Direction side) { return false; }
    @Override public long extractInternalPower(Direction side, long amount, boolean simulate) { return 0; }
    @Override public long maximumInputVoltage(Direction side) { return voltage; }
    @Override public void failFromInputOvervoltage(Direction side, long inputVoltage) {
        if (inputVoltage > voltage) MachineDestruction.destroy(this);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!inventory.isEmpty()) tag.put("Item", inventory.getItem(0).save(registries));
        if (level != null && lastCharge == level.getGameTime()) {
            tag.putLong("LastCharge", lastCharge);
            tag.putLong("Used", used);
        }
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        inventory.setItem(0, ItemStack.parseOptional(registries, tag.getCompound("Item")));
        lastCharge = tag.contains("LastCharge") ? tag.getLong("LastCharge") : Long.MIN_VALUE;
        used = Math.clamp(tag.getLong("Used"), 0L, powerLimit());
    }
}
