package dev.oriontech.neoforge.grid;

import dev.gridengineering.block.WireBlock;
import dev.gridengineering.energy.*;
import dev.kmutliblock.block.entity.EnergyInputHatchBlockEntity;
import dev.oriontech.neoforge.battery.BatteryBufferBlockEntity;
import dev.oriontech.neoforge.machine.SingleMachineBlockEntity;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.pipe.SignalPortBlock;
import dev.oriontech.neoforge.registry.ModPipes;
import dev.oriontech.neoforge.transformer.TransformerBuffer;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;

public final class PrecisionEnergyRegulator extends SignalPortBlock {
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Unit(pos, state); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide || type != ModPipes.ENERGY_REGULATOR_ENTITY.get() ? null
                : (world, pos, current, entity) -> ((Unit)entity).pushDirect();
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof Unit unit)
            server.openMenu(new SimpleMenuProvider((id, inv, p) -> new EnergyRegulatorMenu(id, unit), getName()));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    static final PowerTier[] TIERS = PowerTier.values();
    private static final long UNTYPED_FE = 65_536L;

    public static final class Profile extends Range {
        public PowerTier tier = PowerTier.LV;
        public int milliAmps = 1000;
        public boolean maintain;
        public long target;
    }

    public static final class Unit extends BlockEntity implements Receiver, InternalPowerEndpoint, ConfiguredPowerSource, VoltageAwarePowerSink {
        final Profile[] profiles = new Profile[PROFILES];
        boolean defaultOpen;
        int signal;
        // Park residual FE by voltage so switching profiles cannot transform or strand the next input.
        private final TransformerBuffer[] buffers = new TransformerBuffer[TIERS.length + 1];
        private long transferTick = Long.MIN_VALUE;
        private int transferTier;

        public Unit(BlockPos pos, BlockState state) {
            super(ModPipes.ENERGY_REGULATOR_ENTITY.get(), pos, state);
            for (int i = 0; i < profiles.length; i++) profiles[i] = new Profile();
            profiles[0].enabled = true;
            for (int i = 0; i < buffers.length; i++) buffers[i] = new TransformerBuffer();
        }

        @Override public void onLoad() { super.onLoad(); sample(); }
        @Override public void sample() {
            if (level instanceof ServerLevel server) signal = readSignal(server, worldPosition, getBlockState());
        }
        int active() { return select(profiles, signal); }
        static long powerLimit(PowerTier tier, long milliAmps) {
            return tier.voltage() * milliAmps / 1000;
        }
        private long limit() {
            int index = active();
            if (index < 0) return defaultOpen ? Integer.MAX_VALUE : 0;
            var p = profiles[index];
            return powerLimit(p.tier, p.milliAmps);
        }
        private static int tierOf(long voltage) {
            for (var tier : TIERS) if (tier.voltage() == voltage) return tier.ordinal();
            return voltage == UNTYPED_FE ? TIERS.length : -1;
        }
        private int selectedTier() {
            int index = active();
            if (index >= 0) return profiles[index].tier.ordinal();
            if (transferTick == tick()) return transferTier;
            for (int i = 0; i < buffers.length; i++) if (buffers[i].energy() > 0) return i;
            return -1;
        }
        private boolean eligible(int tier) {
            return tier >= 0 && (transferTick != tick() || transferTier == tier);
        }
        private void transferred(int tier) {
            transferTick = tick();
            transferTier = tier;
            setChanged();
        }
        private Direction output() { return getBlockState().getValue(FACING); }
        public boolean connects(Direction side) { return !isRemoved() && side != null && side.getAxis() == output().getAxis(); }
        private long tick() { return level == null ? 0 : level.getGameTime(); }

        long directCharge() {
            var pos = worldPosition.relative(output());
            if (level == null || !level.hasChunkAt(pos) || level.getBlockState(pos).getBlock() instanceof WireBlock) return -1;
            var device = level.getBlockEntity(pos);
            if (device instanceof SingleMachineBlockEntity machine) return machine.energy();
            if (device instanceof EnergyInputHatchBlockEntity hatch) return hatch.storedEnergy();
            if (device instanceof BatteryBufferBlockEntity battery) return battery.stored();
            var storage = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, output().getOpposite());
            return storage == null || !storage.canReceive() ? -1 : storage.getEnergyStored();
        }

        private long headroom() {
            int index = active();
            if (index < 0 || !profiles[index].maintain) return Long.MAX_VALUE;
            var pos = worldPosition.relative(output());
            if (level == null || !level.hasChunkAt(pos)) return 0;
            if (level.getBlockState(pos).getBlock() instanceof WireBlock) return Long.MAX_VALUE;
            long stored = directCharge();
            return stored < 0 ? 0 : Math.max(0, profiles[index].target - stored);
        }

        @Override public boolean canReceiveInternalPower(Direction side) {
            if (!connects(side) || side == output() || limit() == 0) return false;
            int tier = selectedTier();
            return tier < 0 || eligible(tier) && buffers[tier].energy() < limit();
        }
        @Override public long receiveInternalPower(Direction side, long amount, boolean simulate) {
            // Match GE's fallback voltage for untyped FE sources.
            return receiveInternalPower(side, amount, UNTYPED_FE, simulate);
        }
        @Override public long receiveInternalPower(Direction side, long amount, long incoming, boolean simulate) {
            if (amount <= 0 || !canReceiveInternalPower(side)) return 0;
            int tier = tierOf(incoming);
            int selected = selectedTier();
            if (!eligible(tier) || selected >= 0 && selected != tier) return 0;
            long watts = limit();
            long accepted = buffers[tier].receive(tick(), amount, watts, Math.min(watts, headroom()), simulate);
            if (!simulate && accepted > 0) transferred(tier);
            return accepted;
        }
        @Override public boolean canOutputToGrid(Direction side) { return canExtractInternalPower(side); }
        @Override public boolean canExtractInternalPower(Direction side) { return connects(side) && side == output(); }
        @Override public long getOutputVoltage() {
            int tier = selectedTier();
            return tier < 0 ? 0 : tier == TIERS.length ? UNTYPED_FE : TIERS[tier].voltage();
        }
        @Override public long getOutputAmps() {
            long voltage = getOutputVoltage();
            return voltage > 0 ? Math.ceilDiv(getAvailableOutputPower(), voltage) : 0;
        }
        @Override public long getAvailableOutputPower() {
            int tier = selectedTier();
            long offer = isRemoved() || !eligible(tier) ? 0 : buffers[tier].available(tick(), limit());
            return offer > 0 ? Math.min(offer, headroom()) : 0;
        }
        @Override public long extractInternalPower(Direction side, long amount, boolean simulate) {
            if (!canExtractInternalPower(side)) return 0;
            long offer = getAvailableOutputPower();
            return offer > 0 ? debit(selectedTier(), Math.min(amount, offer), simulate) : 0;
        }
        private long debit(int tier, long amount, boolean simulate) {
            long sent = buffers[tier].extract(tick(), amount, Long.MAX_VALUE, simulate);
            if (sent > 0 && !simulate) transferred(tier);
            return sent;
        }

        private void pushDirect() {
            int tier = selectedTier();
            if (!eligible(tier) || buffers[tier].energy() == 0 || level == null) return;
            long voltage = getOutputVoltage();
            var pos = worldPosition.relative(output());
            if (!level.hasChunkAt(pos) || level.getBlockState(pos).getBlock() instanceof WireBlock) return;
            long offer = getAvailableOutputPower();
            if (offer == 0) return;
            var sink = PowerEndpointAccess.find(level, pos, output().getOpposite());
            if (sink == null || !sink.canReceive()) return;
            if (voltage > sink.maximumInputVoltage()) {
                sink.failFromInputOvervoltage(voltage);
                return;
            }
            long accepted = Math.min(offer, sink.receive(offer, voltage, true));
            if (accepted <= 0) return;
            long current = WireEnergyTransfer.toMicroAmps(accepted, voltage);
            if (current > sink.maximumInputMicroAmps(voltage)) {
                sink.failFromInputOvercurrent(voltage, current);
                return;
            }
            // The sink's charge has already changed. Do not apply the target a second time.
            debit(tier, Math.min(accepted, sink.receive(accepted, voltage, false)), false);
        }

        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
            super.saveAdditional(tag, lookup);
            for (var tier : TIERS) tag.putLong(tier.name(), buffers[tier.ordinal()].energy());
            tag.putLong("FE", buffers[TIERS.length].energy());
            tag.putBoolean("DefaultOpen", defaultOpen);
            var list = new ListTag();
            for (var p : profiles) {
                var row = new CompoundTag();
                row.putBoolean("Enabled", p.enabled);
                row.putInt("Min", p.min);
                row.putInt("Max", p.max);
                row.putInt("Tier", p.tier.ordinal());
                row.putInt("MilliAmps", p.milliAmps);
                row.putBoolean("Maintain", p.maintain);
                row.putLong("Target", p.target);
                list.add(row);
            }
            tag.put("Profiles", list);
        }
        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
            super.loadAdditional(tag, lookup);
            for (var tier : TIERS) buffers[tier.ordinal()].restore(tag.getLong(tier.name()), Long.MAX_VALUE);
            buffers[TIERS.length].restore(tag.getLong("FE"), Integer.MAX_VALUE);
            defaultOpen = tag.getBoolean("DefaultOpen");
            var list = tag.getList("Profiles", Tag.TAG_COMPOUND);
            for (int i = 0; i < Math.min(profiles.length, list.size()); i++) {
                var p = profiles[i];
                var row = list.getCompound(i);
                p.enabled = row.getBoolean("Enabled");
                p.min = Math.clamp(row.getInt("Min"), 0, 15);
                p.max = Math.clamp(row.getInt("Max"), p.min, 15);
                p.tier = TIERS[Math.clamp(row.getInt("Tier"), 0, TIERS.length - 1)];
                p.milliAmps = Math.max(0, row.getInt("MilliAmps"));
                p.maintain = row.getBoolean("Maintain");
                p.target = Math.max(0, row.getLong("Target"));
            }
        }
    }
}
