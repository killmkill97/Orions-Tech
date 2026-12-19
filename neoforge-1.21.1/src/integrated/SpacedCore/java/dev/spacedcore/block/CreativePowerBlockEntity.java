package dev.spacedcore.block;

import dev.spacedcore.registry.NFContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** Infinite FE endpoint for testing and creative builds. */
public final class CreativePowerBlockEntity extends BlockEntity implements IEnergyStorage {
    private static final int MAX_ENERGY = Integer.MAX_VALUE;

    public CreativePowerBlockEntity(BlockPos pos, BlockState state) {
        super(NFContent.CREATIVE_POWER_BLOCK_ENTITY.get(), pos, state);
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        return 0;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        return Math.max(0, maxExtract);
    }

    @Override
    public int getEnergyStored() {
        return MAX_ENERGY;
    }

    @Override
    public int getMaxEnergyStored() {
        return MAX_ENERGY;
    }

    @Override
    public boolean canExtract() {
        return true;
    }

    @Override
    public boolean canReceive() {
        return false;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
    }
}
