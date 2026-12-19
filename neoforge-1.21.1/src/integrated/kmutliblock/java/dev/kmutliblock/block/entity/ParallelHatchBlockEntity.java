package dev.kmutliblock.block.entity;

import dev.kmutliblock.block.ParallelHatchBlock;
import dev.kmutliblock.menu.ParallelHatchMenu;
import dev.kmutliblock.multiblock.MultiblockPart;
import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.registry.ApiContent;
import dev.kmutliblock.voltage.NFVoltageTier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Stores the player-selected parallel core limit for one tiered hatch.
 */
public final class ParallelHatchBlockEntity extends CasingCamouflagedHatchBlockEntity implements MultiblockPart, MenuProvider {
    private static final String CONFIGURED_CORES_TAG = "ConfiguredCores";

    private int configuredCores;

    public ParallelHatchBlockEntity(BlockPos pos, BlockState state) {
        super(ApiContent.PARALLEL_HATCH_BLOCK_ENTITY.get(), pos, state);
    }

    @Override
    public PartRole role() {
        return PartRole.PARALLEL_HATCH;
    }

    @Override
    public NFVoltageTier tier() {
        return this.getBlockState().getBlock() instanceof ParallelHatchBlock block
                ? block.tier()
                : NFVoltageTier.IV;
    }

    @Override
    public BlockPos partPos() {
        return this.worldPosition;
    }

    public int maxCores() {
        return this.getBlockState().getBlock() instanceof ParallelHatchBlock block
                ? block.maxCores()
                : ParallelHatchBlock.maxCoresForTier(NFVoltageTier.IV);
    }

    public int configuredCores() {
        return this.configuredCores <= 0
                ? this.maxCores()
                : Math.min(this.configuredCores, this.maxCores());
    }

    public void setConfiguredCores(int cores) {
        int clamped = Math.max(1, Math.min(this.maxCores(), cores));
        if (this.configuredCores() == clamped && this.configuredCores != 0) {
            return;
        }
        this.configuredCores = clamped;
        this.setChanged();
        if (this.level != null) {
            this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), 3);
        }
    }

    public ContainerData createMenuData() {
        return new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case ParallelHatchMenu.DATA_CONFIGURED_CORES ->
                            ParallelHatchBlockEntity.this.configuredCores();
                    case ParallelHatchMenu.DATA_MAX_CORES ->
                            ParallelHatchBlockEntity.this.maxCores();
                    default -> 0;
                };
            }

            @Override
            public void set(int index, int value) {
                if (index == ParallelHatchMenu.DATA_CONFIGURED_CORES) {
                    ParallelHatchBlockEntity.this.setConfiguredCores(value);
                }
            }

            @Override
            public int getCount() {
                return ParallelHatchMenu.DATA_COUNT;
            }
        };
    }

    @Override
    public Component getDisplayName() {
        return this.getBlockState().getBlock().getName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new ParallelHatchMenu(containerId, inventory, this);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.configuredCores = tag.contains(CONFIGURED_CORES_TAG)
                ? Math.max(1, Math.min(this.maxCores(), tag.getInt(CONFIGURED_CORES_TAG)))
                : 0;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt(CONFIGURED_CORES_TAG, this.configuredCores());
    }
}
