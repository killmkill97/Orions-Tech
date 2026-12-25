package dev.kmutliblock.block.entity;

import dev.gridengineering.energy.CurrentLimitedPowerSink;
import dev.gridengineering.energy.InternalPowerEndpoint;
import dev.gridengineering.energy.VoltageAwarePowerSink;
import dev.gridengineering.energy.VoltageLimitedPowerSink;
import dev.kmutliblock.block.EnergyInputHatchBlock;
import dev.kmutliblock.menu.EnergyInputHatchMenu;
import dev.kmutliblock.multiblock.MultiblockPart;
import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.registry.ApiContent;
import dev.kmutliblock.voltage.NFVoltageTier;
import dev.oriontech.neoforge.laser.BeamDisplay;
import dev.oriontech.neoforge.laser.LaserNetwork;
import dev.oriontech.neoforge.laser.LaserPorts;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.extensions.IMenuProviderExtension;
import org.jetbrains.annotations.Nullable;

public final class EnergyInputHatchBlockEntity extends CasingCamouflagedHatchBlockEntity
        implements dev.oriontech.neoforge.laser.StoredHatchPower, MultiblockPart, InternalPowerEndpoint, VoltageAwarePowerSink,
        CurrentLimitedPowerSink, VoltageLimitedPowerSink, MenuProvider, IMenuProviderExtension, BeamDisplay.Owner {
    private BeamDisplay beams;
    public boolean isCollector() { return getBlockState().getBlock() instanceof LaserPorts.Collector; }
    @Override public BeamDisplay beams() {
        if (beams == null) beams = new BeamDisplay();
        return beams;
    }
    @Override public void onLoad() {
        super.onLoad();
        if (isCollector()) LaserNetwork.collectorChanged(this, true);
    }
    @Override public void onChunkUnloaded() {
        if (isCollector()) LaserNetwork.collectorChanged(this, false);
        super.onChunkUnloaded();
    }
    @Override public void setRemoved() {
        if (isCollector()) LaserNetwork.collectorChanged(this, false);
        super.setRemoved();
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = super.getUpdateTag(registries);
        return beams == null ? tag : beams.write(tag);
    }
    @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.handleUpdateTag(tag, registries);
        if (isCollector()) beams().read(tag);
    }
    @Override public void onDataPacket(net.minecraft.network.Connection connection,
            net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        super.onDataPacket(connection, packet, registries);
        if (isCollector()) beams().read(packet.getTag());
    }
    private static final long MICRO_AMPS_PER_AMP = 1_000_000L;
    private static final String STORED_TAG = "StoredEnergy";
    private static final String STORED_VOLTAGE_TAG = "StoredVoltage";
    private long storedEnergy;
    private final dev.oriontech.neoforge.redstone.PowerSample redstoneFlow=new dev.oriontech.neoforge.redstone.PowerSample();
    public long redstoneInput(){return level==null?0:redstoneFlow.previous(level.getGameTime());}
    private long storedVoltage;
    private boolean roomSupply;
    private boolean failed;
    private long inputTick = Long.MIN_VALUE;
    private long transformTick = Long.MIN_VALUE;
    private long transformedThisTick;
    private long usedMicroAmps;
    private long laserTick = Long.MIN_VALUE, laserReceived;

    public EnergyInputHatchBlockEntity(BlockPos pos, BlockState state) {
        super(ApiContent.ENERGY_INPUT_HATCH_BLOCK_ENTITY.get(), pos, state);
    }

    @Override
    public Component getDisplayName() {
        return this.getBlockState().getBlock().getName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new EnergyInputHatchMenu(containerId, inventory, this);
    }

    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
        buffer.writeVarInt(this.tier().ordinal());
        buffer.writeBoolean(false);
    }

    public ContainerData menuData() {
        return new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case EnergyInputHatchMenu.DATA_STORED_LOW -> low(EnergyInputHatchBlockEntity.this.storedEnergy);
                    case EnergyInputHatchMenu.DATA_STORED_HIGH -> high(EnergyInputHatchBlockEntity.this.storedEnergy);
                    case EnergyInputHatchMenu.DATA_CAPACITY_LOW -> low(EnergyInputHatchBlockEntity.this.capacity());
                    case EnergyInputHatchMenu.DATA_CAPACITY_HIGH -> high(EnergyInputHatchBlockEntity.this.capacity());
                    case EnergyInputHatchMenu.DATA_TIER -> EnergyInputHatchBlockEntity.this.tier().ordinal();
                    case EnergyInputHatchMenu.DATA_BRIDGE -> EnergyInputHatchBlockEntity.this.isBridge() ? 1 : 0;
                    default -> 0;
                };
            }

            @Override
            public void set(int index, int value) {
            }

            @Override
            public int getCount() {
                return EnergyInputHatchMenu.DATA_COUNT;
            }
        };
    }

    @Override
    public PartRole role() {
        return PartRole.ENERGY_INPUT;
    }

    @Override
    public NFVoltageTier tier() {
        if (this.getBlockState().getBlock() instanceof EnergyInputHatchBlock block) {
            return block.tier();
        }
        return NFVoltageTier.LV;
    }

    public int inputAmps() {
        return getBlockState().getBlock() instanceof EnergyInputHatchBlock block ? block.inputAmps() : 2;
    }

    public long maximumInputPower() {
        return tier().voltage() * inputAmps();
    }

    /** Return undelivered freight to its own port, without simulating an external wire. */
    public long restoreDroneEnergy(long amount) {
        if (failed || isRemoved() || amount <= 0) return 0;
        long restored = Math.min(amount, Math.min(maximumInputPower(), remainingCapacity()));
        if (restored > 0) {
            if (storedEnergy == 0) storedVoltage = tier().voltage();
            storedEnergy += restored;
            setChanged();
        }
        return restored;
    }

    /** All transformer output ports drawing from this hatch share its rated throughput. */
    public long drawForTransformer(long requested, boolean simulate) {
        return drawForTransformer(requested, simulate, null);
    }

    public long drawForTransformer(long requested, boolean simulate, @Nullable java.util.List<BlockEntity> changes) {
        if (requested <= 0 || failed || isRemoved() || level == null) return 0;
        long now = level.getGameTime();
        long used = now == transformTick ? transformedThisTick : 0;
        long amount = Math.min(requested, Math.min(storedEnergy(), maximumInputPower() - used));
        if (amount <= 0) return 0;
        if (!simulate) {
            storedEnergy -= amount;
            clearVoltageIfEmpty();
            transformTick = now;
            transformedThisTick = used + amount;
            if (changes == null) setChanged(); else changes.add(this);
        }
        return amount;
    }

    @Override
    public BlockPos partPos() {
        return this.worldPosition;
    }

    @Override
    public long receiveInternalPower(Direction side, long amount, boolean simulate) {
        return this.receiveInternalPower(side, amount, this.tier().voltage(), simulate);
    }

    @Override
    public long receiveInternalPower(Direction side, long amount, long voltage, boolean simulate) {
        if (getBlockState().getBlock() instanceof dev.oriontech.neoforge.laser.LaserPorts.Input) return 0;
        return receivePower(side, amount, voltage, simulate);
    }

    public long receiveLaser(long amount, long voltage, boolean simulate, java.util.List<BlockEntity> changes) {
        if (!(getBlockState().getBlock() instanceof dev.oriontech.neoforge.laser.LaserPorts.Input)
                || voltage != tier().voltage() || isRemoved()) return 0;
        if (failed || level == null || amount <= 0) return 0;
        long now = level.getGameTime();
        long used = laserTick == now ? laserReceived : 0;
        long accepted = Math.min(amount, Math.min(remainingCapacity(), maximumInputPower() - used));
        if (!simulate && accepted > 0) {
            laserTick = now;
            laserReceived = used + accepted;
            storedEnergy += accepted;
            redstoneFlow.record(now,accepted);
            storedVoltage = voltage;
            changes.add(this);
            dev.oriontech.neoforge.machine.MachineHazards.received(this, accepted, voltage);
        }
        return accepted;
    }

    private long receivePower(Direction side, long amount, long voltage, boolean simulate) {
        if (amount <= 0L || voltage <= 0L || this.failed) {
            return 0L;
        }
        if (voltage > this.maximumInputVoltage(side)) {
            if (!simulate) {
                this.fail();
            }
            return 0L;
        }
        int amps = inputAmps();
        long maxPower = amps == 2 ? maximumInputPower() : voltage * amps;
        if (simulate && amps > 2) amount = Math.min(amount, maxPower);
        if (amount > maxPower) {
            if (!simulate) {
                this.fail();
            }
            return 0L;
        }
        long now = level == null ? 0 : level.getGameTime();
        long used = inputTick == now ? usedMicroAmps : 0;
        long accepted = Math.min(amount, this.remainingCapacity());
        if (amps > 2) {
            long remainingMicroAmps = amps * MICRO_AMPS_PER_AMP - used;
            accepted = Math.min(accepted, remainingMicroAmps * voltage / MICRO_AMPS_PER_AMP);
        }
        if (!simulate && accepted > 0L) {
            if (amps > 2) {
                inputTick = now;
                usedMicroAmps = used + (accepted * MICRO_AMPS_PER_AMP + voltage - 1) / voltage;
            }
            this.storedEnergy += accepted;
            redstoneFlow.record(now,accepted);
            this.storedVoltage = voltage;
            this.setChanged();
            dev.oriontech.neoforge.machine.MachineHazards.received(this, accepted, voltage);
        }
        return accepted;
    }

    @Override
    public long extractInternalPower(Direction side, long amount, boolean simulate) {
        return 0L;
    }

    @Override
    public boolean canReceiveInternalPower(Direction side) {
        return !(getBlockState().getBlock() instanceof dev.oriontech.neoforge.laser.LaserPorts.Input)
                && !this.failed && this.remainingCapacity() > 0L;
    }

    @Override
    public boolean canExtractInternalPower(Direction side) {
        return false;
    }

    @Override
    public long maximumInputMicroAmps(Direction side, long voltage) {
        return inputAmps() * MICRO_AMPS_PER_AMP;
    }

    @Override
    public void failFromInputOvercurrent(Direction side, long voltage, long incomingMicroAmps) {
        this.fail();
    }

    @Override
    public long maximumInputVoltage(Direction side) {
        return this.tier().voltage();
    }

    @Override
    public void failFromInputOvervoltage(Direction side, long voltage) {
        this.fail();
    }

    public long storedEnergy() {
        return this.storedEnergy;
    }

    public boolean consumeEnergy(long amount, boolean simulate) {
        if (amount <= 0L) {
            return true;
        }
        if (this.storedEnergy < amount) {
            return false;
        }
        if (!simulate) {
            this.storedEnergy -= amount;
            this.clearVoltageIfEmpty();
            this.setChanged();
        }
        return true;
    }

    public long capacity() {
        long maxPower = maximumInputPower();
        return maxPower > Long.MAX_VALUE / 20L ? Long.MAX_VALUE : maxPower * 20L;
    }

    public boolean isBridge() {
        return false;
    }

    /** Only ordinary tiered energy-input hatches power a room; bridges remain pass-through devices. */
    public boolean canSupplyRoom() {
        return this.getBlockState().getBlock() instanceof EnergyInputHatchBlock;
    }

    public void setRoomSupply(boolean roomSupply) {
        this.roomSupply = roomSupply;
    }

    public boolean consumeForRoom(long amount, boolean simulate) {
        return this.roomSupply && this.canSupplyRoom() && this.consumeEnergy(amount, simulate);
    }

    private void clearVoltageIfEmpty() {
        if (this.storedEnergy <= 0L) {
            this.storedEnergy = 0L;
            this.storedVoltage = 0L;
        }
    }

    private long remainingCapacity() {
        long capacity = this.capacity();
        return this.storedEnergy >= capacity ? 0L : capacity - this.storedEnergy;
    }

    private static int low(long value) {
        return (int)(value & 0xFFFF_FFFFL);
    }

    private static int high(long value) {
        return (int)((value >>> 32) & 0xFFFF_FFFFL);
    }

    private void fail() {
        if (this.failed || this.level == null || this.level.isClientSide) {
            return;
        }
        this.failed = true;
        dev.oriontech.neoforge.machine.MachineDestruction.destroy(this);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.storedEnergy = Math.max(0L, tag.getLong(STORED_TAG));
        this.storedVoltage = Math.max(0L, tag.getLong(STORED_VOLTAGE_TAG));
        this.roomSupply = false;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong(STORED_TAG, Math.max(0L, this.storedEnergy));
        tag.putLong(STORED_VOLTAGE_TAG, Math.max(0L, this.storedVoltage));
    }
}
