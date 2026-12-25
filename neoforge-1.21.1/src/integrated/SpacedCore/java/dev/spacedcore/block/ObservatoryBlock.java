package dev.spacedcore.block;

import com.mojang.serialization.MapCodec;
import dev.kmutliblock.block.MachineControllerBlock;
import dev.spacedcore.block.entity.ObservatoryBlockEntity;
import dev.spacedcore.registry.NFContent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Space controllers share machine interactions but keep their own simulation and menu. */
public final class ObservatoryBlock extends MachineControllerBlock {
    private final Kind kind;
    private final MapCodec<ObservatoryBlock> codec;

    public ObservatoryBlock(BlockBehaviour.Properties properties) {
        this(properties, Kind.OBSERVATORY);
    }

    public ObservatoryBlock(BlockBehaviour.Properties properties, Kind kind) {
        super(properties);
        this.kind = kind == null ? Kind.OBSERVATORY : kind;
        this.codec = simpleCodec(newProperties -> new ObservatoryBlock(newProperties, this.kind));
    }

    @Override
    public net.minecraft.resources.ResourceLocation machineId() {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(this);
    }

    public Kind kind() {
        return this.kind;
    }

    @Override
    protected MapCodec<? extends ObservatoryBlock> codec() {
        return this.codec;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof ObservatoryBlockEntity observatory) {
            observatory.clearCamoParts(level);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ObservatoryBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level,
            BlockState state,
            BlockEntityType<T> blockEntityType
    ) {
        return level.isClientSide
                ? null
                : createTickerHelper(
                        blockEntityType,
                        NFContent.OBSERVATORY_BLOCK_ENTITY.get(),
                        ObservatoryBlockEntity::serverTick
                );
    }

    @Override
    protected void openControllerMenu(Level level, BlockPos pos, Player player) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ObservatoryBlockEntity observatory) {
            player.openMenu(observatory);
        }
    }

    public enum Kind {
        OBSERVATORY,
        SPACE_CENTER,
        GROUND_LOGISTICS,
        CELESTIAL_CONTROL_TOWER
    }
}
