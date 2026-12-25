package dev.spacedcore.block.entity;

import dev.spacedcore.block.RocketFuelTankBlock;
import dev.spacedcore.registry.NFContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Stores only the optional appearance of a rocket fuel tank. Fuel itself lives on the rocket. */
public final class RocketFuelTankBlockEntity extends BlockEntity {
    private static final String CAMO_STATE_TAG = "CamoState";
    @Nullable
    private volatile BlockState camoState;

    public RocketFuelTankBlockEntity(BlockPos pos, BlockState state) {
        super(NFContent.ROCKET_FUEL_TANK_BLOCK_ENTITY.get(), pos, state);
    }

    public boolean hasCamo() {
        return camoState != null;
    }

    public BlockState displayedState() {
        BlockState displayed = camoState;
        if (displayed != null) {
            return displayed;
        }
        BlockState base = getBlockState();
        return base.hasProperty(RocketFuelTankBlock.CAMO)
                ? base.setValue(RocketFuelTankBlock.CAMO, false)
                : base;
    }

    public boolean setCamoState(@Nullable BlockState state) {
        BlockState normalized = normalize(state);
        if ((camoState == null && normalized == null) || camoState != null && camoState.equals(normalized)) {
            return false;
        }
        camoState = normalized;
        updateCamoFlag();
        return true;
    }

    public boolean clearCamoState() {
        return setCamoState(null);
    }

    /** Reads the displayed state without constructing a block entity, for virtual rocket parts. */
    public static BlockState readDisplayedState(
            BlockState baseState,
            CompoundTag blockEntityData,
            HolderLookup<Block> blocks
    ) {
        BlockState base = baseState.hasProperty(RocketFuelTankBlock.CAMO)
                ? baseState.setValue(RocketFuelTankBlock.CAMO, false)
                : baseState;
        if (!blockEntityData.contains(CAMO_STATE_TAG, Tag.TAG_COMPOUND)) {
            return base;
        }
        try {
            BlockState camo = NbtUtils.readBlockState(blocks, blockEntityData.getCompound(CAMO_STATE_TAG));
            return normalize(camo) == null ? base : camo;
        } catch (RuntimeException ignored) {
            return base;
        }
    }

    @Nullable
    private static BlockState normalize(@Nullable BlockState state) {
        if (state == null || NFContent.isRocketTank(state) || state.isAir()) {
            return null;
        }
        return state;
    }

    private void updateCamoFlag() {
        setChanged();
        if (level == null) {
            return;
        }
        BlockState state = getBlockState();
        BlockState updated = state.hasProperty(RocketFuelTankBlock.CAMO)
                ? state.setValue(RocketFuelTankBlock.CAMO, hasCamo())
                : state;
        if (updated != state) {
            level.setBlock(worldPosition, updated, Block.UPDATE_ALL);
        }
        // The block state selects the model and the block entity supplies its disguise.
        level.sendBlockUpdated(worldPosition, state, updated, Block.UPDATE_CLIENTS);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) {
            updateCamoFlag();
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        BlockState state = readDisplayedState(getBlockState(), tag, registries.lookupOrThrow(Registries.BLOCK));
        camoState = state.is(getBlockState().getBlock()) ? null : state;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (camoState != null) {
            tag.put(CAMO_STATE_TAG, NbtUtils.writeBlockState(camoState));
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        BlockState before = camoState;
        // An empty tag clears the disguise. A replacement can keep CAMO=true,
        // so neighbours also need a rebuild when only the tag changes.
        loadWithComponents(packet.getTag(), registries);
        if (before != camoState && level != null && level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }
}
