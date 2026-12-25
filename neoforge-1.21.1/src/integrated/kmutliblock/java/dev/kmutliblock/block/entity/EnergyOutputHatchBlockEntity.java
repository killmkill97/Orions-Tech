package dev.kmutliblock.block.entity;

import dev.gridengineering.energy.ConfiguredPowerSource;
import dev.oriontech.neoforge.substation.block.entity.SubstationControllerBlockEntity;
import dev.gridengineering.energy.InternalPowerEndpoint;
import dev.kmutliblock.block.EnergyOutputHatchBlock;
import dev.kmutliblock.multiblock.MultiblockPart;
import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.registry.ApiContent;
import dev.kmutliblock.voltage.NFVoltageTier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Long-backed Grid Engineering power source exposed by the multiblock API. */
public final class EnergyOutputHatchBlockEntity extends CasingCamouflagedHatchBlockEntity
        implements MultiblockPart, InternalPowerEndpoint, ConfiguredPowerSource, dev.oriontech.neoforge.laser.BeamDisplay.Owner {
    private dev.oriontech.neoforge.laser.BeamDisplay beams;
    @Override public dev.oriontech.neoforge.laser.BeamDisplay beams() {
        if (beams == null) beams = new dev.oriontech.neoforge.laser.BeamDisplay();
        return beams;
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = super.getUpdateTag(registries);
        return beams == null ? tag : beams.write(tag);
    }
    @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.handleUpdateTag(tag, registries);
        if (isLaserOutput()) beams().read(tag);
    }
    @Override public void onDataPacket(net.minecraft.network.Connection connection,
            net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        super.onDataPacket(connection, packet, registries);
        if (isLaserOutput()) beams().read(packet.getTag());
    }
    private static final String STORED_TAG = "StoredEnergy";
    private static final String RATE_TAG = "OutputRate";
    private static final String CONTROLLER_TAG = "Controller";

    private long storedEnergy;
    private long outputRate;
    private @Nullable BlockPos controllerPos;
    private long lastOutputTick = Long.MIN_VALUE;
    private long outputThisTick;

    private @Nullable BlockPos substationPos;

    public void linkSubstation(SubstationControllerBlockEntity station) {
        substationPos = station.getBlockPos();
    }

    private long drawSubstation(long amount, boolean simulate) {
        if (controllerPos != null || substationPos == null || level == null || !level.hasChunkAt(substationPos)) return 0;
        return level.getBlockEntity(substationPos) instanceof SubstationControllerBlockEntity station
                ? station.draw(worldPosition, amount, simulate) : 0;
    }

    public EnergyOutputHatchBlockEntity(BlockPos pos, BlockState state) {
        super(ApiContent.ENERGY_OUTPUT_HATCH_BLOCK_ENTITY.get(), pos, state);
    }

    @Override public PartRole role() { return PartRole.ENERGY_OUTPUT; }
    @Override public BlockPos partPos() { return this.worldPosition; }

    @Override
    public NFVoltageTier tier() {
        return this.getBlockState().getBlock() instanceof EnergyOutputHatchBlock block
                ? block.tier()
                : NFVoltageTier.LV;
    }

    public long outputAmps() {
        return this.getBlockState().getBlock() instanceof EnergyOutputHatchBlock block
                ? block.outputAmps()
                : 2L;
    }

    public void configure(BlockPos controllerPos, long rate) {
        BlockPos nextController = controllerPos.immutable();
        long nextRate = Math.max(0L, rate);
        if (nextController.equals(this.controllerPos)
                && nextRate == this.outputRate) {
            return;
        }
        this.controllerPos = nextController;
        this.outputRate = nextRate;
        this.storedEnergy = Math.min(this.storedEnergy, this.capacity());
        this.setChanged();
    }

    public void unbind(BlockPos controllerPos) {
        if (this.controllerPos != null && this.controllerPos.equals(controllerPos)) {
            this.controllerPos = null;
            this.outputRate = 0L;
            this.setChanged();
        }
    }

    public long storedEnergy() {
        return Math.max(0L, this.storedEnergy);
    }

    public boolean leakEnergy() {
        if (storedEnergy <= 0) return false;
        storedEnergy -= dev.oriontech.neoforge.machine.MachineLeakage.loss(storedEnergy);
        return true;
    }

    public long remainingCapacity() {
        return Math.max(0L, this.capacity() - this.storedEnergy);
    }

    public long addGenerated(long amount, boolean simulate) {
        long accepted = Math.min(Math.max(0L, amount), this.remainingCapacity());
        if (!simulate && accepted > 0L) {
            this.storedEnergy += accepted;
            this.setChanged();
        }
        return accepted;
    }

    public long acceptDelivery(long amount) {
        if (isLaserOutput() || isRemoved()) return 0;
        return addGenerated(Math.min(amount, maximumOutputThisTick()), false);
    }

    // Delivered FE belongs to this hatch. Direct station draw resumes after the buffer drains.
    private boolean buffered() {
        return controllerPos != null || storedEnergy > 0;
    }

    public long capacity() {
        long maxOutput = this.maximumOutputThisTick();
        long voltageBuffer = maxOutput > Long.MAX_VALUE / 20L ? Long.MAX_VALUE : maxOutput * 20L;
        long rateBuffer = this.outputRate > Long.MAX_VALUE / 2L ? Long.MAX_VALUE : this.outputRate * 2L;
        return Math.max(voltageBuffer, rateBuffer);
    }

    @Override
    public long receiveInternalPower(Direction side, long amount, boolean simulate) {
        return 0L;
    }

    @Override
    public long extractInternalPower(Direction side, long amount, boolean simulate) {
        if (isLaserOutput()) return 0;
        if (!buffered()) {
            long extracted = drawSubstation(Math.min(amount, remainingOutputBudget()), simulate);
            if (!simulate) outputThisTick += extracted;
            return extracted;
        }
        if (!this.canExtractInternalPower(side) || amount <= 0L) {
            return 0L;
        }
        long extracted = Math.min(Math.min(amount, this.remainingOutputBudget()), this.storedEnergy);
        if (!simulate && extracted > 0L) {
            this.storedEnergy -= extracted;
            this.outputThisTick += extracted;
            this.setChanged();
        }
        return extracted;
    }

    @Override public boolean canReceiveInternalPower(Direction side) { return false; }
    @Override public boolean canExtractInternalPower(Direction side) {
        if (isLaserOutput()) return false;
        return buffered() ? this.storedEnergy > 0L : drawSubstation(1, true) > 0;
    }
    @Override public long getOutputVoltage() { return this.tier().voltage(); }

    @Override
    public long getOutputAmps() {
        if (!this.canExtractInternalPower(Direction.NORTH)) {
            return 0L;
        }
        long voltage = this.getOutputVoltage();
        long available = this.getAvailableOutputPower();
        return Math.min(this.outputAmps(), Math.max(1L, 1L + (Math.max(1L, available) - 1L) / voltage));
    }

    @Override public long getAvailableOutputPower() { if (isLaserOutput()) return 0; return !buffered() ? drawSubstation(remainingOutputBudget(), true) : Math.min(this.storedEnergy, this.remainingOutputBudget()); }
    @Override public boolean canOutputToGrid(Direction side) { return this.canExtractInternalPower(side); }

    private long remainingOutputBudget() {
        long maximumOutput = this.maximumOutputThisTick();
        if (this.level == null) {
            return maximumOutput;
        }
        long gameTime = this.level.getGameTime();
        if (gameTime != this.lastOutputTick) {
            this.lastOutputTick = gameTime;
            this.outputThisTick = 0L;
        }
        return Math.max(0L, maximumOutput - this.outputThisTick);
    }

    @Override public boolean isAvailableForMultiblock() { return !isLaserOutput(); }

    public boolean isLaserOutput() {
        return getBlockState().getBlock() instanceof dev.oriontech.neoforge.laser.LaserPorts.Output;
    }

    public long drawLaser(SubstationControllerBlockEntity station, long requested, boolean simulate, java.util.List<net.minecraft.world.level.block.entity.BlockEntity> changes) {
        if (!isLaserOutput() || !station.isActiveTransformer() || isRemoved() || level != station.getLevel()) return 0;
        long drawn = station.draw(worldPosition, Math.min(requested, remainingOutputBudget()), simulate, changes);
        if (!simulate) outputThisTick += drawn;
        return drawn;
    }

    private long maximumOutputThisTick() {
        return this.getBlockState().getBlock() instanceof EnergyOutputHatchBlock block
                ? block.maximumOutputPower()
                : this.tier().twoAmpPower();
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.storedEnergy = Math.max(0L, tag.getLong(STORED_TAG));
        this.outputRate = Math.max(0L, tag.getLong(RATE_TAG));
        this.controllerPos = tag.contains(CONTROLLER_TAG) ? BlockPos.of(tag.getLong(CONTROLLER_TAG)) : null;
        this.storedEnergy = Math.min(this.storedEnergy, this.capacity());
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong(STORED_TAG, this.storedEnergy());
        tag.putLong(RATE_TAG, Math.max(0L, this.outputRate));
        if (this.controllerPos != null) {
            tag.putLong(CONTROLLER_TAG, this.controllerPos.asLong());
        }
    }
}
