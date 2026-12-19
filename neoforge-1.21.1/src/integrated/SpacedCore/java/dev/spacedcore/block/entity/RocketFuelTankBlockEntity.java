package dev.spacedcore.block.entity;

import dev.spacedcore.block.RocketFuelTankBlock;
import dev.spacedcore.registry.NFContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Stores only the optional appearance of a rocket fuel tank. Fuel itself lives on the rocket. */
public final class RocketFuelTankBlockEntity extends BlockEntity {
    private static final String CAMO_STATE_TAG = "CamoState";
    @Nullable
    private BlockState camoState;

    public RocketFuelTankBlockEntity(BlockPos pos, BlockState state) {
        super(NFContent.ROCKET_FUEL_TANK_BLOCK_ENTITY.get(), pos, state);
    }

    public boolean hasCamo() {
        return camoState != null;
    }

    public BlockState displayedState() {
        if (camoState != null) {
            return camoState;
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
            return camo.getBlock() == baseState.getBlock() ? base : camo;
        } catch (RuntimeException ignored) {
            return base;
        }
    }

    @Nullable
    private static BlockState normalize(@Nullable BlockState state) {
        if (state == null || state.is(NFContent.ROCKET_FUEL_TANK.get()) || state.is(Blocks.AIR)) {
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
        // The block-state update changes visibility, while the block-entity
        // update carries the displayed block state.  Send both together so a
        // client immediately stops rendering a removed camo block.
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
        camoState = null;
        if (tag.contains(CAMO_STATE_TAG, Tag.TAG_COMPOUND)) {
            BlockState state = readDisplayedState(
                    getBlockState(), tag, registries.lookupOrThrow(Registries.BLOCK)
            );
            if (!state.is(getBlockState().getBlock())) {
                camoState = state;
            }
        }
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
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }
}
