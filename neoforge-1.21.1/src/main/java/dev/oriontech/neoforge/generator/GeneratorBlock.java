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
    private dev.oriontech.neoforge.redstone.Control port(BlockGetter level,BlockPos pos,Direction side){
        return side!=null && level.getBlockEntity(pos) instanceof GeneratorBlockEntity generator
                ?generator.control(side.getOpposite()):null;
    }
    @Override protected boolean isSignalSource(BlockState state){return true;}
    @Override public boolean canConnectRedstone(BlockState state,BlockGetter level,BlockPos pos,Direction side){
        return port(level,pos,side)!=null;
    }
    @Override protected int getSignal(BlockState state,BlockGetter level,BlockPos pos,Direction side){
        var control=port(level,pos,side);
        return control==null?0:control.strength();
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving){
        if(!state.is(next.getBlock()) && level instanceof ServerLevel && level.getBlockEntity(pos) instanceof GeneratorBlockEntity generator
                && generator.moduleCount()>0){
            popResource(level,pos,new net.minecraft.world.item.ItemStack(
                    dev.oriontech.neoforge.registry.ModItems.REDSTONE_CONTROLLER_MODULE.get(),generator.moduleCount()));
        }
        super.onRemove(state,level,pos,next,moving);
    }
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
