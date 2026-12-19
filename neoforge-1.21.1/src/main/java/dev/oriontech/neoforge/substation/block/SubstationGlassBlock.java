package dev.oriontech.neoforge.substation.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Substation glass shell block.
 *
 * <p>Using {@link HalfTransparentBlock} keeps adjacent battery glass faces from being
 * rendered against each other and lets the translucent block model behave like vanilla glass.</p>
 */
public final class SubstationGlassBlock extends HalfTransparentBlock {
    public static final MapCodec<SubstationGlassBlock> CODEC = simpleCodec(SubstationGlassBlock::new);

    public SubstationGlassBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends SubstationGlassBlock> codec() {
        return CODEC;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacentState, Direction direction) {
        return adjacentState.is(this) || super.skipRendering(state, adjacentState, direction);
    }
}
