package dev.spacedcore.wire;

import com.mojang.serialization.MapCodec;
import dev.spacedcore.registry.NFContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;

/** High-capacity wire using the same connection shape and endpoint rules as copper wire. */
public final class TitaniumWireBlock extends BaseEntityBlock {
    private final MapCodec<TitaniumWireBlock> codec;

    public TitaniumWireBlock(BlockBehaviour.Properties properties) {
        super(properties);
        codec = simpleCodec(TitaniumWireBlock::new);
        registerDefaultState(stateDefinition.any()
                .setValue(CopperWireBlock.DOWN, false).setValue(CopperWireBlock.UP, false)
                .setValue(CopperWireBlock.NORTH, false).setValue(CopperWireBlock.SOUTH, false)
                .setValue(CopperWireBlock.WEST, false).setValue(CopperWireBlock.EAST, false));
    }

    @Override protected MapCodec<? extends TitaniumWireBlock> codec() { return codec; }
    @Override protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CopperWireBlock.DOWN, CopperWireBlock.UP, CopperWireBlock.NORTH, CopperWireBlock.SOUTH, CopperWireBlock.WEST, CopperWireBlock.EAST);
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new TitaniumWireBlockEntity(pos, state); }
    @Override @Nullable public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, NFContent.TITANIUM_WIRE_BLOCK_ENTITY.get(), TitaniumWireBlockEntity::serverTick);
    }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        if (!state.is(oldState.getBlock())) CopperWireBlock.updateConnections(level, pos);
    }
    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean moving) {
        CopperWireBlock.updateConnections(level, pos);
    }
    @Override protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return state.setValue(CopperWireBlock.property(direction), CopperWireBlock.canConnect(level, pos, direction));
    }
    @Override protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return CopperWireBlock.shapeFor(state);
    }
}
