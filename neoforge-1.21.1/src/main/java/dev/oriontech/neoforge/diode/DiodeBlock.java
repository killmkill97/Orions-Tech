package dev.oriontech.neoforge.diode;

import com.mojang.serialization.MapCodec;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.transformer.TransformerBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;

public final class DiodeBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty CURRENT_STEP = IntegerProperty.create("current_step", 0, 4);
    private final PowerTier tier;

    public DiodeBlock(BlockBehaviour.Properties properties, PowerTier tier) {
        super(properties);
        this.tier = tier;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(CURRENT_STEP, 0));
    }

    public long voltage() { return tier.voltage(); }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return simpleCodec(p -> new DiodeBlock(p, tier)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, CURRENT_STEP);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (TransformerBlock.adjacent(context.getLevel(), context.getClickedPos())) return null;
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }
    @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return !TransformerBlock.adjacent(level, pos);
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new DiodeBlockEntity(pos, state); }
}
