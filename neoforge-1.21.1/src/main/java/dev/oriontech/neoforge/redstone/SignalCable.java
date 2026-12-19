package dev.oriontech.neoforge.redstone;

import java.util.Map;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.shapes.*;

public final class SignalCable extends Block {
    private static final Map<Direction,BooleanProperty> SIDES = PipeBlock.PROPERTY_BY_DIRECTION;
    private static final IntegerProperty POWER = BlockStateProperties.POWER;
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final VoxelShape[] SHAPES = new VoxelShape[64];

    static {
        for (int mask=0; mask<64; mask++) {
            var shape = box(5,5,5,11,11,11);
            for (var d : DIRECTIONS) if ((mask & 1<<d.ordinal())!=0) {
                int x=d.getStepX()*5, y=d.getStepY()*5, z=d.getStepZ()*5;
                shape=Shapes.or(shape,box(5+x,5+y,5+z,11+x,11+y,11+z));
            }
            SHAPES[mask]=shape.optimize();
        }
    }

    private final boolean fixed;

    public SignalCable() { this(false); }

    public SignalCable(boolean fixed) {
        super(Properties.of().strength(.5f).sound(SoundType.METAL).noOcclusion().isRedstoneConductor((s,l,p)->false));
        this.fixed=fixed;
        var state=defaultBlockState().setValue(POWER,0);
        for(var key:SIDES.values()) state=state.setValue(key,false);
        registerDefaultState(state);
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(POWER);
        SIDES.values().forEach(builder::add);
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        int mask=0;
        for(var d:DIRECTIONS) if(state.getValue(SIDES.get(d))) mask|=1<<d.ordinal();
        return SHAPES[mask];
    }
    @Override protected boolean isSignalSource(BlockState state) {return true;}
    @Override protected int getSignal(BlockState state,BlockGetter level,BlockPos pos,Direction direction) {
        return state.getValue(POWER);
    }
    @Override public boolean canConnectRedstone(BlockState state,BlockGetter level,BlockPos pos,Direction side) {return true;}

    private BlockState resolve(BlockState state, Level level, BlockPos pos) {
        int power=0;
        for(var side:DIRECTIONS) {
            var p=pos.relative(side);
            if(!level.hasChunkAt(p)) {
                state=state.setValue(SIDES.get(side),false);
                continue;
            }
            var other=level.getBlockState(p);
            boolean wire=other.getBlock() instanceof SignalCable || other.is(Blocks.REDSTONE_WIRE);
            int value=wire ? other.getValue(POWER)-(fixed?0:1) : level.getSignal(p,side);
            power=Math.max(power,value);
            boolean connected=wire || value>0 || other.canRedstoneConnectTo(level,p,side)
                    || other.is(Blocks.REDSTONE_LAMP) || other.is(Blocks.PISTON) || other.is(Blocks.STICKY_PISTON);
            state=state.setValue(SIDES.get(side),connected);
        }
        return state.setValue(POWER,Math.min(15,power));
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        var state=resolve(defaultBlockState(),ctx.getLevel(),ctx.getClickedPos());
        return fixed ? state.setValue(POWER,0) : state;
    }
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving) {
        if(!old.is(this)&&!level.isClientSide)level.scheduleTick(pos,this,1);
    }
    @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block other,BlockPos from,boolean moving) {
        // Vanilla's neighbor updater queues cascades. Recompute on the change itself so
        // a short pulse cannot disappear before a scheduled cable tick runs.
        if(!(level instanceof ServerLevel server))return;
        if(fixed && other==this && level.hasChunkAt(from) && level.getBlockState(from).is(this)){
            // The network has already been powered as a unit. Only the arm can change here.
            var next=resolve(state,level,pos).setValue(POWER,state.getValue(POWER));
            if(next!=state)level.setBlock(pos,next,UPDATE_CLIENTS);
            return;
        }
        tick(state,server,pos,server.random);
    }
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        var next=resolve(state,level,pos);
        if(!fixed){
            if(next!=state)level.setBlock(pos,next,UPDATE_ALL);
            return;
        }
        // Dark lines with no local signal only need to update their connection arms.
        var shape=next.setValue(POWER,state.getValue(POWER));
        if(shape!=state)level.setBlock(pos,shape,UPDATE_CLIENTS);
        if(next.getValue(POWER)>0 || state.getValue(POWER)>0)FixedCableSignal.refresh(level,pos,this);
    }
}
