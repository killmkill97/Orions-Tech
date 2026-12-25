package dev.oriontech.neoforge.redstone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED;

/** The facing points out of the gate. Signal queries point into it. */
public abstract class DirectionalGate extends Block {
    protected DirectionalGate() {
        super(Properties.of().strength(3,6).sound(SoundType.METAL).isRedstoneConductor((s,l,p)->false));
        registerDefaultState(defaultBlockState().setValue(HORIZONTAL_FACING,Direction.NORTH).setValue(POWERED,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(HORIZONTAL_FACING,POWERED);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(HORIZONTAL_FACING,ctx.getHorizontalDirection());
    }
    @Override protected BlockState rotate(BlockState s,Rotation r){return s.setValue(HORIZONTAL_FACING,r.rotate(s.getValue(HORIZONTAL_FACING)));}
    @Override protected BlockState mirror(BlockState s,Mirror m){return s.rotate(m.getRotation(s.getValue(HORIZONTAL_FACING)));}
    @Override protected boolean isSignalSource(BlockState s){return true;}
    protected boolean acceptsInput(BlockState state,Direction face) {return false;}
    @Override public boolean canConnectRedstone(BlockState state,BlockGetter level,BlockPos pos,Direction side) {
        if(side==null)return false;
        var face=side.getOpposite();
        return face==state.getValue(HORIZONTAL_FACING) || acceptsInput(state,face);
    }
    @Override protected int getSignal(BlockState s,BlockGetter level,BlockPos pos,Direction d) {
        return s.getValue(POWERED)&&s.getValue(HORIZONTAL_FACING)==d.getOpposite()?15:0;
    }
    @Override protected int getDirectSignal(BlockState s,BlockGetter level,BlockPos pos,Direction d) {
        return getSignal(s,level,pos,d);
    }

    protected static boolean input(ServerLevel level,BlockPos pos,Direction side) {
        var source=pos.relative(side);
        return level.hasChunkAt(source) && level.getSignal(source,side)>0;
    }

    protected void output(BlockState state,ServerLevel level,BlockPos pos,boolean powered) {
        if(powered==state.getValue(POWERED))return;
        level.setBlock(pos,state.setValue(POWERED,powered),UPDATE_ALL);
        notifyFront(level,pos,state.getValue(HORIZONTAL_FACING));
    }

    private void notifyFront(Level level,BlockPos pos,Direction front) {
        var target=pos.relative(front);
        if(level.hasChunkAt(target))level.updateNeighborsAtExceptFromFacing(target,this,front.getOpposite());
    }

    public void rotated(ServerLevel level,BlockPos pos,Direction before,Direction after) {
        var state=level.getBlockState(pos);
        if(!state.is(this))return;
        if(state.getValue(POWERED)){
            notifyFront(level,pos,before);
            notifyFront(level,pos,after);
        }
        neighborChanged(state,level,pos,this,pos,false);
    }

    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
        super.onRemove(state,level,pos,next,moving);
        if(!level.isClientSide && state.getValue(POWERED) && !next.is(this))
            notifyFront(level,pos,state.getValue(HORIZONTAL_FACING));
    }
}
