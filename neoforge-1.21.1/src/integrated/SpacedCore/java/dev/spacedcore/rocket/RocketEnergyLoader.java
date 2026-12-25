package dev.spacedcore.rocket;

import dev.gridengineering.energy.ConfiguredPowerSource;
import dev.gridengineering.energy.InternalPowerEndpoint;
import dev.gridengineering.energy.VoltageAwarePowerSink;
import dev.gridengineering.energy.VoltageLimitedPowerSink;
import dev.oriontech.neoforge.machine.MachineDestruction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Transfer directly to/from the ship. All faces share one current budget. */
public final class RocketEnergyLoader extends RocketFacilityBlockEntity implements InternalPowerEndpoint,
        ConfiguredPowerSource, VoltageAwarePowerSink, VoltageLimitedPowerSink {
    private final long voltage;
    private long tick = Long.MIN_VALUE, used;

    RocketEnergyLoader(BlockPos pos, BlockState state, long voltage) {
        super(pos, state);
        this.voltage = voltage;
    }

    private long transfer(boolean input, long amount, boolean simulate) {
        var ship = docked();
        if (ship == null || level == null || isRemoved() || input != loading()) return 0;
        long now = level.getGameTime();
        long spent = tick == now ? used : 0;
        long actual = ship.freight.transfer(input, Math.min(amount, voltage * 4 - spent), simulate);
        if (!simulate && actual > 0) {
            tick = now;
            used = spent + actual;
        }
        return actual;
    }

    @Override public long getOutputVoltage() { return voltage; }
    @Override public long getOutputAmps() { return 4; }
    @Override public boolean canReceiveInternalPower(Direction side) { return loading(); }
    @Override public long maximumInputVoltage(Direction side) { return loading() ? voltage : 0; }
    @Override public void failFromInputOvervoltage(Direction side, long offered) {
        if (loading() && offered > voltage) MachineDestruction.destroy(this);
    }
    @Override public long receiveInternalPower(Direction side, long amount, boolean simulate) {
        return transfer(true, amount, simulate);
    }
    @Override public long receiveInternalPower(Direction side, long amount, long offered, boolean simulate) {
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
