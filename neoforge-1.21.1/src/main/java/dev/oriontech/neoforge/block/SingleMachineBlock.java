package dev.oriontech.neoforge.block;

import dev.oriontech.neoforge.machine.MachineKind;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.machine.SingleMachineBlockEntity;
import dev.oriontech.neoforge.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockBehaviour;
import com.mojang.serialization.MapCodec;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

public final class SingleMachineBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty ACTIVE = BlockStateProperties.LIT;
    private final MachineKind kind;
    private final PowerTier tier;

    public SingleMachineBlock(Properties properties, MachineKind kind, PowerTier tier) {
        super(properties);
        this.kind = kind;
        this.tier = tier;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(ACTIVE, false));
    }

    public MachineKind kind() { return kind; }
    public PowerTier tier() { return tier; }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() {
        return BlockBehaviour.simpleCodec(properties -> new SingleMachineBlock(properties, kind, tier));
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()).setValue(ACTIVE, false);
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(FACING, ACTIVE);
    }

    @Override protected boolean isSignalSource(BlockState state){return true;}
    @Override public boolean canConnectRedstone(BlockState s,net.minecraft.world.level.BlockGetter level,BlockPos pos,Direction side){
        return side!=null && level.getBlockEntity(pos) instanceof SingleMachineBlockEntity machine && machine.control(side.getOpposite())!=null;
    }
    @Override protected int getSignal(BlockState s,net.minecraft.world.level.BlockGetter level,BlockPos pos,Direction side){
        if(level.getBlockEntity(pos) instanceof SingleMachineBlockEntity machine){
            var control=machine.control(side.getOpposite());
            if(control!=null && control.emitting())return 15;
        }
        return 0;
    }

    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving){
        if(!state.is(next.getBlock()) && level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof SingleMachineBlockEntity machine)
            dev.oriontech.neoforge.me.module.ModuleAttachment.drop(server,machine);
        super.onRemove(state,level,pos,next,moving);
    }

    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Nullable @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SingleMachineBlockEntity(ModBlocks.SINGLE_MACHINE_ENTITY.get(), pos, state, kind, tier);
    }

    @Nullable @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlocks.SINGLE_MACHINE_ENTITY.get(),
                (tickerLevel, pos, tickerState, machine) -> {
                    if (tickerLevel instanceof ServerLevel serverLevel) {
                        SingleMachineBlockEntity.tick(serverLevel, pos, tickerState, machine);
                    }
                });
    }

    @Nullable @Override public BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Nullable @Override public BlockState mirror(BlockState state, net.minecraft.world.level.block.Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
}
