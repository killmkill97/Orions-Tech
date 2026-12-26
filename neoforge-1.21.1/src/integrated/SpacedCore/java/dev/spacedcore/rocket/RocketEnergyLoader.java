package dev.spacedcore.rocket;

import dev.gridengineering.energy.ConfiguredPowerSource;
import dev.gridengineering.energy.CurrentLimitedPowerSink;
import dev.gridengineering.energy.InternalPowerEndpoint;
import dev.gridengineering.energy.VoltageAwarePowerSink;
import dev.gridengineering.energy.VoltageLimitedPowerSink;
import dev.oriontech.neoforge.machine.MachineDestruction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Transfer directly to/from the ship. All faces share one current budget. */
public final class RocketEnergyLoader extends RocketFacilityBlockEntity implements InternalPowerEndpoint,
        ConfiguredPowerSource, VoltageAwarePowerSink, VoltageLimitedPowerSink, CurrentLimitedPowerSink {
    private final long voltage;
    private final int amps;
    private long tick = Long.MIN_VALUE, used;

    RocketEnergyLoader(BlockPos pos, BlockState state, long voltage, int amps) {
        super(pos, state);
        this.voltage = voltage;
        this.amps = amps;
    }

    private long transfer(boolean input, long amount, boolean simulate) {
        if (level == null || level.isClientSide || isRemoved() || amount <= 0 || input != loading()) return 0;
        long now = level.getGameTime();
        long spent = tick == now ? used : 0;
        long remaining = voltage * amps - spent;
        if (input && !simulate && amount > remaining) {
            MachineDestruction.destroy(this);
            return 0;
        }
        var ship = docked();
        if (ship == null || remaining <= 0) return 0;
        long actual = ship.freight.transfer(input, Math.min(amount, remaining), simulate);
        if (!simulate && actual > 0) {
            tick = now;
            used = spent + actual;
        }
        return actual;
    }

    @Override public long getOutputVoltage() { return voltage; }
    @Override public long getOutputAmps() { return amps; }
    @Override public long maximumInputMicroAmps(Direction side, long offered) {
        return loading() ? amps * 1_000_000L : 0;
    }
    @Override public void failFromInputOvercurrent(Direction side, long offered, long incomingMicroAmps) {
        if (loading() && incomingMicroAmps > maximumInputMicroAmps(side, offered)) MachineDestruction.destroy(this);
    }
    @Override public boolean canReceiveInternalPower(Direction side) { return loading(); }
    @Override public long maximumInputVoltage(Direction side) { return loading() ? voltage : 0; }
    @Override public void failFromInputOvervoltage(Direction side, long offered) {
        if (loading() && offered > voltage) MachineDestruction.destroy(this);
    }
    @Override public long receiveInternalPower(Direction side, long amount, boolean simulate) {
        return transfer(true, amount, simulate);
    }
    @Override public long receiveInternalPower(Direction side, long amount, long offered, boolean simulate) {
        if (amount <= 0) return 0;
        if (offered != voltage) {
            if (!simulate) failFromInputOvervoltage(side, offered);
            return 0;
        }
        return transfer(true, amount, simulate);
    }
    @Override public boolean canExtractInternalPower(Direction side) { return !loading(); }
    @Override public boolean canOutputToGrid(Direction side) { return !loading(); }
    @Override public long getAvailableOutputPower() { return transfer(false, Long.MAX_VALUE, true); }
    @Override public long extractInternalPower(Direction side, long amount, boolean simulate) {
        return transfer(false, amount, simulate);
    }
}
