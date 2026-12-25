package dev.oriontech.neoforge.pipe;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;

/** Shared placement and wrench controls for devices with an independent redstone input. */
public abstract class SignalPortBlock extends Block implements EntityBlock {
    public interface Receiver { void sample(); }

    public static class Range {
        public boolean enabled;
        public int min, max=15;
    }
    public static int select(Range[] ranges,int signal){
        for(int i=0;i<ranges.length;i++){
            var p=ranges[i];
            if(p.enabled && signal>=p.min && signal<=p.max)return i;
        }
        return -1;
    }
    public static int readSignal(ServerLevel level,BlockPos pos,BlockState state){
        var side=state.getValue(SIGNAL);
        var source=pos.relative(side);
        return level.hasChunkAt(source)?level.getSignal(source,side):0;
    }
    public static final DirectionProperty SIGNAL = DirectionProperty.create("signal_face");
    public static final int PROFILES = 9;

    protected SignalPortBlock(){
        super(Properties.of().strength(3,6).sound(SoundType.METAL).isRedstoneConductor((s,l,p)->false));
        registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH).setValue(SIGNAL,Direction.WEST));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(FACING,SIGNAL);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var outlet=context.getNearestLookingDirection();
        return defaultBlockState().setValue(FACING,outlet)
                .setValue(SIGNAL,context.getHorizontalDirection().getCounterClockWise());
    }
    @Override protected BlockState rotate(BlockState s,Rotation r) {
        return s.setValue(FACING,r.rotate(s.getValue(FACING))).setValue(SIGNAL,r.rotate(s.getValue(SIGNAL)));
    }
    @Override protected BlockState mirror(BlockState s,Mirror m) {
        return s.setValue(FACING,m.mirror(s.getValue(FACING))).setValue(SIGNAL,m.mirror(s.getValue(SIGNAL)));
    }
    @Override public boolean canConnectRedstone(BlockState state,BlockGetter level,BlockPos pos,Direction side) {
        return side!=null && state.getValue(SIGNAL)==side.getOpposite();
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
                                                        Player player,InteractionHand hand,BlockHitResult hit) {
        if(!PipeBlock.isWrench(stack))return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        Direction side=hit.getDirection();
        if(player.isShiftKeyDown()||!player.mayBuild()||state.getValue(FACING).getAxis()==side.getAxis())return ItemInteractionResult.FAIL;
        if(level instanceof ServerLevel server) {
            server.setBlock(pos,state.setValue(SIGNAL,side),UPDATE_ALL);
            if(server.getBlockEntity(pos) instanceof Receiver valve)valve.sample();
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block other,BlockPos from,boolean moving) {
        if(level instanceof ServerLevel && level.getBlockEntity(pos) instanceof Receiver receiver)receiver.sample();
    }
}
