package dev.oriontech.neoforge.battery;

import dev.gridengineering.energy.ConfiguredPowerSource;
import dev.gridengineering.energy.InternalPowerEndpoint;
import dev.gridengineering.energy.VoltageAwarePowerSink;
import dev.gridengineering.energy.VoltageLimitedPowerSink;
import dev.oriontech.neoforge.machine.MachineDestruction;
import dev.oriontech.neoforge.machine.MachineHazards;
import dev.oriontech.neoforge.machine.MachineLeakage;
import dev.oriontech.neoforge.registry.ModBatteryBuffers;
import dev.oriontech.neoforge.substation.block.SubstationBatteryBlock;
import dev.oriontech.neoforge.tool.MachineWorkControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

public final class BatteryBufferBlockEntity extends BlockEntity implements MenuProvider, InternalPowerEndpoint,
        ConfiguredPowerSource, VoltageAwarePowerSink, VoltageLimitedPowerSink {
    public static final int SLOTS = 4;
    private final long voltage;
    // Only substation cells use this pool. Portable charge always lives on the actual stack.
    private long reserve;
    private int legacyStep = -1;
    private long inputTick = Long.MIN_VALUE, outputTick = Long.MIN_VALUE;
    private long inputUsed, outputUsed;

    private final SimpleContainer inventory = new SimpleContainer(SLOTS) {
        @Override public int getMaxStackSize() { return 1; }
        @Override public boolean canPlaceItem(int slot, ItemStack stack) { return accepts(stack); }
        @Override public boolean stillValid(Player player) {
            return Container.stillValidBlockEntity(BatteryBufferBlockEntity.this, player);
        }
    };
    private final IItemHandler automation = new InvWrapper(inventory);

    public BatteryBufferBlockEntity(BlockPos pos, BlockState state) {
        super(ModBatteryBuffers.ENTITY.get(), pos, state);
        voltage = ((BatteryBufferBlock)state.getBlock()).tier().voltage();
        inventory.addListener(changed -> setChanged());
    }

    static boolean accepts(ItemStack stack) {
        return stack.getItem() instanceof EnergyBatteryItem
                || stack.getItem() instanceof BlockItem item && item.getBlock() instanceof SubstationBatteryBlock;
    }

    Container inventory() { return inventory; }
    public IItemHandler automation() { return automation; }
    @Override public Component getDisplayName() { return getBlockState().getBlock().getName(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory player, Player owner) {
        return new BatteryBufferMenu(id, player, this);
    }

    public Direction input() { return getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING); }
    public Direction output() { return input().getOpposite(); }
    public boolean connects(Direction side) { return side == input() || side == output(); }
    public int currentStep() { return getBlockState().getValue(BatteryBufferBlock.CURRENT_STEP); }
    public int amps() { return 1 << currentStep(); }
    @Override public long getOutputAmps() { return amps(); }
    @Override public long getOutputVoltage() { return voltage; }

    public void setCurrentStep(int requested) {
        if (!(level instanceof ServerLevel server) || isRemoved()) return;
        int step = Math.clamp(requested, 0, 4);
        if (step == currentStep()) return;
        server.setBlock(worldPosition, getBlockState().setValue(BatteryBufferBlock.CURRENT_STEP, step), Block.UPDATE_ALL);
        server.invalidateCapabilities(worldPosition);
    }

    @Override public void onLoad() {
        super.onLoad();
        // Old saves kept both limits on the block entity. Never raise either limit during migration.
        if (legacyStep >= 0 && level instanceof ServerLevel) {
            setCurrentStep(legacyStep);
            legacyStep = -1;
            setChanged();
        }
    }

    private static long add(long a, long b) {
        return a > Long.MAX_VALUE - b ? Long.MAX_VALUE : a + b;
    }

    public long capacity() {
        long total = 0;
        for (int i = 0; i < SLOTS; i++) {
            var item = inventory.getItem(i).getItem();
            if (item instanceof EnergyBatteryItem battery) total = add(total, battery.capacity());
            else if (item instanceof BlockItem block && block.getBlock() instanceof SubstationBatteryBlock cell)
                total = add(total, cell.capacity());
        }
        return total;
    }

    public long stored() {
        long total = reserve;
        for (int i = 0; i < SLOTS; i++) {
            var stack = inventory.getItem(i);
            if (stack.getItem() instanceof EnergyBatteryItem) total = add(total, EnergyBatteryItem.stored(stack));
        }
        return total;
    }

    long reserve() { return reserve; }

    public boolean leakEnergy() {
        if (reserve <= 0) return false;
        reserve -= MachineLeakage.loss(reserve);
        return true;
    }

    private boolean enabled() {
        return level instanceof ServerLevel && !isRemoved() && !MachineWorkControl.paused(this);
    }

    @Override public boolean canReceiveInternalPower(Direction side) {
        return side == input() && enabled() && stored() < capacity();
    }

    @Override public long maximumInputVoltage(Direction side) {
        return side == input() ? voltage : 0;
    }

    @Override public void failFromInputOvervoltage(Direction side, long offered) {
        if (side == input() && offered > voltage && enabled()) MachineDestruction.destroy(this);
    }

    @Override public long receiveInternalPower(Direction side, long amount, boolean simulate) {
        return receiveInternalPower(side, amount, voltage, simulate);
    }

    @Override public long receiveInternalPower(Direction side, long amount, long offered, boolean simulate) {
        if (amount <= 0 || side != input() || !enabled()) return 0;
        if (offered != voltage) {
            if (!simulate) failFromInputOvervoltage(side, offered);
            return 0;
        }
        long now = level.getGameTime();
        long used = inputTick == now ? inputUsed : 0;
        long accepted = Math.min(amount, Math.min(voltage * amps() - used, capacity() - stored()));
        if (accepted <= 0) return 0;
        if (!simulate) {
            long left = transferItems(accepted, true);
            reserve += left;
            inputTick = now;
            inputUsed = used + accepted;
            setChanged();
            MachineHazards.received(this, accepted, voltage);
        }
        return accepted;
    }

    // Called only on committed transfers. GE probes must never modify the stacks.
    private long transferItems(long remaining, boolean charge) {
        for (int i = 0; i < SLOTS && remaining > 0; i++) {
            var stack = inventory.getItem(i);
            if (!(stack.getItem() instanceof EnergyBatteryItem)) continue;
            var storage = stack.getCapability(Capabilities.EnergyStorage.ITEM);
            if (storage == null) continue;
            remaining -= charge ? storage.receiveEnergy((int)remaining, false) : storage.extractEnergy((int)remaining, false);
        }
        return remaining;
    }

    @Override public boolean canOutputToGrid(Direction side) { return canExtractInternalPower(side); }
    @Override public boolean canExtractInternalPower(Direction side) {
        return side == output() && getAvailableOutputPower() > 0;
    }

    @Override public long getAvailableOutputPower() {
        if (!enabled()) return 0;
        long stored = stored();
        if (stored == 0 || stored > capacity()) return 0;
        long used = outputTick == level.getGameTime() ? outputUsed : 0;
        return Math.min(stored, Math.max(0L, voltage * getOutputAmps() - used));
    }

    @Override public long extractInternalPower(Direction side, long amount, boolean simulate) {
        if (side != output() || amount <= 0) return 0;
        long requested = Math.min(amount, getAvailableOutputPower());
        if (requested == 0 || simulate) return requested;
        long local = Math.min(reserve, requested);
        reserve -= local;
        long sent = requested - transferItems(requested - local, false);
        long now = level.getGameTime();
        outputUsed = (outputTick == now ? outputUsed : 0) + sent;
        outputTick = now;
        setChanged();
        return sent;
    }

    @Override protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (reserve > 0) builder.set(EnergyBatteryItem.ENERGY.get(), reserve);
    }

    @Override protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        reserve = Math.max(0L, input.getOrDefault(EnergyBatteryItem.ENERGY.get(), 0L));
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong("Reserve", reserve);
        for (int i = 0; i < SLOTS; i++) {
            var stack = inventory.getItem(i);
            if (!stack.isEmpty()) tag.put("Cell" + i, stack.save(registries));
        }
        if (level != null && inputTick == level.getGameTime()) {
            tag.putLong("InputTick", inputTick);
            tag.putLong("InputUsed", inputUsed);
        }
        if (level != null && outputTick == level.getGameTime()) {
            tag.putLong("OutputTick", outputTick);
            tag.putLong("OutputUsed", outputUsed);
        }
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        reserve = Math.max(0L, tag.getLong("Reserve"));
        legacyStep = tag.contains("InputStep") || tag.contains("OutputStep")
                ? Math.clamp(Math.min(tag.getInt("InputStep"), tag.getInt("OutputStep")), 0, 4) : -1;
        for (int i = 0; i < SLOTS; i++) {
            var stack = ItemStack.parseOptional(registries, tag.getCompound("Cell" + i));
            inventory.setItem(i, accepts(stack) ? stack : ItemStack.EMPTY);
        }
        inputTick = tag.contains("InputTick") ? tag.getLong("InputTick") : Long.MIN_VALUE;
        outputTick = tag.contains("OutputTick") ? tag.getLong("OutputTick") : Long.MIN_VALUE;
        inputUsed = Math.clamp(tag.getLong("InputUsed"), 0L, voltage * 16);
        outputUsed = Math.clamp(tag.getLong("OutputUsed"), 0L, voltage * 16);
    }
}
