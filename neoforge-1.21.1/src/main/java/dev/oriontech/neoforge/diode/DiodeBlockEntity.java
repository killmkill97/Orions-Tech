package dev.oriontech.neoforge.diode;

import dev.gridengineering.energy.*;
import dev.oriontech.neoforge.machine.MachineDestruction;
import dev.oriontech.neoforge.registry.ModDiodes;
import dev.oriontech.neoforge.transformer.TransformerBlock;
import dev.oriontech.neoforge.transformer.TransformerBuffer;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class DiodeBlockEntity extends BlockEntity implements InternalPowerEndpoint, ConfiguredPowerSource,
        VoltageAwarePowerSink, VoltageLimitedPowerSink {
    private final TransformerBuffer buffer = new TransformerBuffer();

    public DiodeBlockEntity(BlockPos pos, BlockState state) { super(ModDiodes.ENTITY.get(), pos, state); }

    public Direction input() { return getBlockState().getValue(DiodeBlock.FACING); }
    public Direction output() { return input().getOpposite(); }
    public boolean leakEnergy() { return buffer.leakEnergy(); }
    public long capacity() { return getOutputVoltage() * 16 * 32; }
    private long tick() { return level == null ? 0 : level.getGameTime(); }
    private boolean usable() { return !isRemoved() && level != null && !TransformerBlock.adjacent(level, worldPosition); }

    public boolean connects(Direction side) { return (side == input() || side == output()) && usable(); }

    public void adjust(boolean decrease) {
        setCurrentStep(getBlockState().getValue(DiodeBlock.CURRENT_STEP) + (decrease ? -1 : 1));
    }

    public void setCurrentStep(int requested) {
        if (level == null || level.isClientSide) return;
        int step = getBlockState().getValue(DiodeBlock.CURRENT_STEP);
        int next = Math.clamp(requested, 0, 4);
        if (next == step) return;
        level.setBlock(worldPosition, getBlockState().setValue(DiodeBlock.CURRENT_STEP, next), Block.UPDATE_ALL);
        level.invalidateCapabilities(worldPosition);
    }

    @Override public long getOutputVoltage() { return ((DiodeBlock)getBlockState().getBlock()).voltage(); }
    @Override public long getOutputAmps() { return 1L << getBlockState().getValue(DiodeBlock.CURRENT_STEP); }
    private long outputLimit() { return getOutputVoltage() * getOutputAmps(); }
    @Override public long getAvailableOutputPower() { return usable() ? buffer.available(tick(), outputLimit()) : 0; }
    @Override public boolean canOutputToGrid(Direction side) { return canExtractInternalPower(side); }
    @Override public boolean canExtractInternalPower(Direction side) { return side == output() && usable(); }
    @Override public boolean canReceiveInternalPower(Direction side) {
        return side == input() && usable() && buffer.energy() < capacity();
    }

    @Override public long receiveInternalPower(Direction side, long amount, boolean simulate) {
        return receiveInternalPower(side, amount, getOutputVoltage(), simulate);
    }

    @Override public long receiveInternalPower(Direction side, long amount, long voltage, boolean simulate) {
        if (amount <= 0 || side != input() || !usable()) return 0;
        if (voltage != getOutputVoltage()) {
            if (!simulate && voltage > getOutputVoltage()) MachineDestruction.destroy(this);
            return 0;
        }
        long accepted = buffer.receive(tick(), amount, Long.MAX_VALUE, capacity(), simulate);
        if (!simulate && accepted > 0) {
            setChanged();
            dev.oriontech.neoforge.machine.MachineHazards.received(this, accepted, voltage);
        }
        return accepted;
    }

    @Override public long maximumInputVoltage(Direction side) { return side == input() && usable() ? getOutputVoltage() : 0; }
    @Override public void failFromInputOvervoltage(Direction side, long voltage) {
        if (side == input() && usable() && voltage > getOutputVoltage()) MachineDestruction.destroy(this);
    }

    @Override public long extractInternalPower(Direction side, long amount, boolean simulate) {
        if (!canExtractInternalPower(side)) return 0;
        long extracted = buffer.extract(tick(), amount, outputLimit(), simulate);
        if (!simulate && extracted > 0) setChanged();
        return extracted;
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        buffer.restore(tag.getLong("Energy"), capacity());
    }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong("Energy", buffer.energy());
    }
}
