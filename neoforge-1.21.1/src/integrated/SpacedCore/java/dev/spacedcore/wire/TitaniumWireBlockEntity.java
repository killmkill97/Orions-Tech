package dev.spacedcore.wire;

import dev.spacedcore.registry.NFContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** FE storage and transfer for titanium wire. */
public final class TitaniumWireBlockEntity extends BlockEntity implements IEnergyStorage {
    public static final int TRANSFER_RATE = 4_194_304;
    public static final int CAPACITY = TRANSFER_RATE;
    private int energy;

    public TitaniumWireBlockEntity(BlockPos pos, BlockState state) { super(NFContent.TITANIUM_WIRE_BLOCK_ENTITY.get(), pos, state); }
    public static void serverTick(Level level, BlockPos pos, BlockState state, TitaniumWireBlockEntity wire) { wire.tickServer(); }

    private void tickServer() {
        if (level == null || level.isClientSide) return;
        for (Direction direction : Direction.values()) if (getBlockState().getValue(CopperWireBlock.property(direction))) {
            BlockPos adjacent = worldPosition.relative(direction);
            IEnergyStorage source = level.getCapability(Capabilities.EnergyStorage.BLOCK, adjacent, direction.getOpposite());
            if (source == null && level.getBlockEntity(adjacent) instanceof IEnergyStorage storage) source = storage;
            if (source != null && source.canExtract() && energy < CAPACITY) {
                int moved = source.extractEnergy(Math.min(TRANSFER_RATE, CAPACITY - energy), false);
                if (moved > 0) energy += moved;
            }
        }
        for (Direction direction : Direction.values()) if (getBlockState().getValue(CopperWireBlock.property(direction)) && energy > 0) {
            BlockPos adjacent = worldPosition.relative(direction);
            IEnergyStorage target = level.getCapability(Capabilities.EnergyStorage.BLOCK, adjacent, direction.getOpposite());
            if (target == null && level.getBlockEntity(adjacent) instanceof IEnergyStorage storage) target = storage;
            if (target != null && target.canReceive()) {
                int moved = target.receiveEnergy(Math.min(TRANSFER_RATE, energy), false);
                if (moved > 0) { energy -= moved; setChanged(); }
            }
        }
    }
    @Override public int receiveEnergy(int maxReceive, boolean simulate) { int accepted = Math.min(Math.max(0, maxReceive), CAPACITY - energy); if (!simulate && accepted > 0) { energy += accepted; setChanged(); } return accepted; }
    @Override public int extractEnergy(int maxExtract, boolean simulate) { int extracted = Math.min(Math.max(0, maxExtract), energy); if (!simulate && extracted > 0) { energy -= extracted; setChanged(); } return extracted; }
    @Override public int getEnergyStored() { return energy; }
    @Override public int getMaxEnergyStored() { return CAPACITY; }
    @Override public boolean canExtract() { return true; }
    @Override public boolean canReceive() { return true; }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) { super.loadAdditional(tag, lookup); energy = Math.clamp(tag.getInt("Energy"), 0, CAPACITY); }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) { super.saveAdditional(tag, lookup); tag.putInt("Energy", energy); }
}
