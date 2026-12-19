package dev.oriontech.neoforge.substation.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

public final class ActiveTransformerBlock extends SubstationControllerBlock {
    public static final BooleanProperty FORMED = BooleanProperty.create("formed");
    private static final MapCodec<ActiveTransformerBlock> CODEC = simpleCodec(ActiveTransformerBlock::new);

    public ActiveTransformerBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FORMED, false));
    }

    @Override protected MapCodec<ActiveTransformerBlock> codec() { return CODEC; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FORMED);
    }
}
