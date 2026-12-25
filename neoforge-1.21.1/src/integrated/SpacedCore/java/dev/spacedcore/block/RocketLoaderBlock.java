package dev.spacedcore.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

/** Common facing and load/unload state shared by rocket automation blocks. */
public abstract class RocketLoaderBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LOADING = BooleanProperty.create("loading");

    protected RocketLoaderBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, net.minecraft.core.Direction.NORTH)
                .setValue(LOADING, true));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LOADING);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    // Re-evaluate saved pipe arms on the first server tick, after capabilities are available.
    public static void refreshPipes(net.minecraft.server.level.ServerLevel level, BlockPos pos, boolean items) {
        for (var side : net.minecraft.core.Direction.values()) {
            var neighbor = pos.relative(side);
            if (!level.hasChunkAt(neighbor)) continue;
            var block = level.getBlockState(neighbor).getBlock();
            if (items ? block instanceof dev.oriontech.neoforge.itempipe.ItemPipeBlock
                    : block instanceof dev.oriontech.neoforge.pipe.PipeBlock) {
                level.scheduleTick(neighbor, block, 1);
            }
        }
    }

    public static boolean isLoading(BlockState state) {
        return state.hasProperty(LOADING) && state.getValue(LOADING);
    }

    public static BlockState toggleMode(BlockState state) {
        return state.cycle(LOADING);
    }
}
