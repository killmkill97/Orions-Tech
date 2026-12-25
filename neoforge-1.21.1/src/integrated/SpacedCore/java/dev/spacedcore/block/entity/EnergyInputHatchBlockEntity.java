package dev.spacedcore.block.entity;

import dev.spacedcore.block.EnergyInputHatchBlock;
import dev.spacedcore.block.RoomBridgeBlock;
import dev.spacedcore.menu.EnergyInputHatchMenu;
import dev.spacedcore.multiblock.MultiblockPart;
import dev.spacedcore.multiblock.PartRole;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.voltage.NFVoltageTier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.extensions.IMenuProviderExtension;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

/** Standalone FE input hatch used by Spaced Core. */
public final class EnergyInputHatchBlockEntity extends BlockEntity
        implements dev.oriontech.neoforge.laser.StoredHatchPower, MultiblockPart, MenuProvider, IMenuProviderExtension, IEnergyStorage,
        dev.gridengineering.energy.InternalPowerEndpoint, dev.gridengineering.energy.VoltageAwarePowerSink {
    public static final int CAPACITY = 262_140;
    private static final String STORED_TAG = "StoredEnergy";
    private int storedEnergy;
    private boolean roomSupply;

    public EnergyInputHatchBlockEntity(BlockPos pos, BlockState state) {
        super(NFContent.ENERGY_INPUT_HATCH_BLOCK_ENTITY.get(), pos, state);
    }

    public static void serverTickBridge(Level level, BlockPos pos, BlockState state,
                                        EnergyInputHatchBlockEntity hatch) { }

    @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }

    @Nullable
    @Override public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new EnergyInputHatchMenu(containerId, inventory, this);
    }

    @Override public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
        buffer.writeVarInt(NFVoltageTier.LV.ordinal());
        buffer.writeBoolean(isBridge());
    }

    public ContainerData menuData() {
        return new ContainerData() {
            @Override public int get(int index) {
                return switch (index) {
                    case EnergyInputHatchMenu.DATA_STORED_LOW -> storedEnergy;
                    case EnergyInputHatchMenu.DATA_STORED_HIGH -> 0;
                    case EnergyInputHatchMenu.DATA_CAPACITY_LOW -> CAPACITY;
                    case EnergyInputHatchMenu.DATA_CAPACITY_HIGH -> 0;
                    case EnergyInputHatchMenu.DATA_TIER -> NFVoltageTier.LV.ordinal();
                    case EnergyInputHatchMenu.DATA_BRIDGE -> isBridge() ? 1 : 0;
                    default -> 0;
                };
            }
            @Override public void set(int index, int value) { }
            @Override public int getCount() { return EnergyInputHatchMenu.DATA_COUNT; }
        };
    }

    @Override public PartRole role() { return PartRole.ENERGY_INPUT; }
    @Override public NFVoltageTier tier() { return NFVoltageTier.LV; }
    @Override public BlockPos partPos() { return worldPosition; }

    public long storedEnergy() { return storedEnergy; }
    public long capacity() { return CAPACITY; }
    public boolean consumeEnergy(long amount, boolean simulate) {
        if (amount <= 0 || storedEnergy < amount) return amount <= 0;
        if (!simulate) { storedEnergy -= (int) amount; setChanged(); }
        return true;
    }
    public boolean isBridge() {
        return getBlockState().getBlock() instanceof RoomBridgeBlock bridge
                && bridge.kind() == RoomBridgeBlock.Kind.ENERGY;
    }
    public boolean canSupplyRoom() { return getBlockState().getBlock() instanceof EnergyInputHatchBlock; }
    public void setRoomSupply(boolean value) { roomSupply = value; }
    public boolean consumeForRoom(long amount, boolean simulate) {
        if (!roomSupply || !canSupplyRoom() || amount <= 0 || storedEnergy < amount) return false;
        if (!simulate) { storedEnergy -= (int) amount; setChanged(); }
        return true;
    }

    @Override public int receiveEnergy(int maxReceive, boolean simulate) {
        if (maxReceive <= 0) return 0;
        int accepted = Math.min(maxReceive, CAPACITY - storedEnergy);
        if (!simulate && accepted > 0) { storedEnergy += accepted; setChanged(); }
        return accepted;
    }
    @Override public int extractEnergy(int maxExtract, boolean simulate) {
        if (maxExtract <= 0) return 0;
        int extracted = Math.min(maxExtract, storedEnergy);
        if (!simulate && extracted > 0) { storedEnergy -= extracted; setChanged(); }
        return extracted;
    }
    @Override public int getEnergyStored() { return storedEnergy; }
    @Override public int getMaxEnergyStored() { return CAPACITY; }
    @Override public boolean canExtract() { return true; }
    @Override public boolean canReceive() { return true; }

    public long receiveInternalPower(Direction side, long amount, boolean simulate) {
        return receiveEnergy((int) Math.min(Integer.MAX_VALUE, Math.max(0, amount)), simulate);
    }
    public long receiveInternalPower(Direction side, long amount, long voltage, boolean simulate) {
        long accepted = receiveInternalPower(side, amount, simulate);
        if (!simulate && accepted > 0) dev.oriontech.neoforge.machine.MachineHazards.received(this, accepted, voltage);
        return accepted;
    }
    public long extractInternalPower(Direction side, long amount, boolean simulate) {
        return extractEnergy((int) Math.min(Integer.MAX_VALUE, Math.max(0, amount)), simulate);
    }
    public boolean canReceiveInternalPower(Direction side) { return canReceive() && storedEnergy < CAPACITY; }
    public boolean canExtractInternalPower(Direction side) { return canExtract() && storedEnergy > 0; }
    public long maximumInputMicroAmps(Direction side, long voltage) { return Long.MAX_VALUE; }
    public void failFromInputOvercurrent(Direction side, long voltage, long incomingMicroAmps) { }
    public long maximumInputVoltage(Direction side) { return Long.MAX_VALUE; }
    public void failFromInputOvervoltage(Direction side, long voltage) { }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        storedEnergy = Math.max(0, Math.min(CAPACITY, tag.getInt(STORED_TAG)));
        roomSupply = false;
    }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(STORED_TAG, storedEnergy);
    }
}
