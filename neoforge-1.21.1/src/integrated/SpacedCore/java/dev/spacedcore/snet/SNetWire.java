package dev.spacedcore.snet;

import dev.spacedcore.wire.CopperWireBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Shares only the geometry of the space cable. No energy capability, BE or ticker. */
public final class SNetWire extends Block {
    public SNetWire(Properties properties) {
        super(properties);
        BlockState state = stateDefinition.any();
        for (var side : Direction.values()) state = state.setValue(CopperWireBlock.property(side), false);
        registerDefaultState(state);
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        for (var side : Direction.values()) builder.add(CopperWireBlock.property(side));
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState();
        for (var side : Direction.values()) {
            var pos = context.getClickedPos().relative(side);
            if (context.getLevel().hasChunkAt(pos)) {
                state = state.setValue(CopperWireBlock.property(side), SNet.connects(context.getLevel().getBlockState(pos)));
            }
        }
        return state;
    }

    @Override protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor,
                                                LevelAccessor level, BlockPos pos, BlockPos next) {
        return state.setValue(CopperWireBlock.property(side), SNet.connects(neighbor));
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return CopperWireBlock.shapeFor(state);
    }

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (!old.is(this)) SNet.changed(level, pos);
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!next.is(this)) SNet.changed(level, pos);
        super.onRemove(state, level, pos, next, moving);
    }
}
