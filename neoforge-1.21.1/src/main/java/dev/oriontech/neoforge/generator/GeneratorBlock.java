package dev.oriontech.neoforge.generator;

import com.mojang.serialization.MapCodec;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.registry.ModGenerators;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;

public final class GeneratorBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final DirectionProperty OUTPUT = DirectionProperty.create("output");
    public static final BooleanProperty ACTIVE = BlockStateProperties.LIT;
    private final PowerTier tier;
    private final net.minecraft.resources.ResourceLocation kind;
    public GeneratorBlock(Properties properties, PowerTier tier, net.minecraft.resources.ResourceLocation kind) {
        super(properties); this.tier = tier; this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(OUTPUT, Direction.SOUTH).setValue(ACTIVE, false));
    }
    public PowerTier tier() { return tier; }
    public net.minecraft.resources.ResourceLocation kind() { return kind; }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return simpleCodec(properties -> new GeneratorBlock(properties, tier, kind)); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, OUTPUT, ACTIVE); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction front = context.getHorizontalDirection().getOpposite();
        return defaultBlockState().setValue(FACING, front).setValue(OUTPUT, front.getOpposite());
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new GeneratorBlockEntity(ModGenerators.ENTITY.get(), pos, state, tier, kind); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModGenerators.ENTITY.get(),
                (world, pos, bs, be) -> GeneratorBlockEntity.tick((ServerLevel) world, pos, bs, be));
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))).setValue(OUTPUT, rotation.rotate(state.getValue(OUTPUT))); }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING))).setValue(OUTPUT, mirror.mirror(state.getValue(OUTPUT)));
    }
}
