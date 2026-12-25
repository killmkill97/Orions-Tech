package dev.oriontech.neoforge.redstone;

import dev.oriontech.neoforge.pipe.PipeConnectionData;
import dev.oriontech.neoforge.pipe.PipeConnections;
import java.util.Map;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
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

    public enum Mode { NORMAL, FIXED, REPEATER }
    final Mode mode;

    public SignalCable() { this(Mode.NORMAL); }

    public SignalCable(Mode mode) {
        super(Properties.of().strength(.5f).sound(SoundType.METAL).noOcclusion().isRedstoneConductor((s,l,p)->false));
        this.mode=mode;
        var state=defaultBlockState().setValue(POWER,0);
        for(var key:SIDES.values()) state=state.setValue(key,false);
        registerDefaultState(state);
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(POWER);
        SIDES.values().forEach(builder::add);
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        if(ctx instanceof EntityCollisionContext entity && entity.getEntity() instanceof Player player
                && dev.oriontech.neoforge.pipe.PipeBlock.showsConnectionGrid(player))return Shapes.block();
        return physicalShape(state);
    }
    @Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext ctx) {
        return physicalShape(state);
    }
    private static VoxelShape physicalShape(BlockState state) {
        int mask=0;
        for(var d:DIRECTIONS) if(connected(state,d)) mask|=1<<d.ordinal();
        return SHAPES[mask];
    }
    public static boolean connected(BlockState state,Direction side) {
        return state.getValue(SIDES.get(side));
    }
    @Override protected boolean isSignalSource(BlockState state) {return true;}
    @Override protected int getSignal(BlockState state,BlockGetter level,BlockPos pos,Direction direction) {
        int power=state.getValue(POWER);
        return power!=0 && canConnectRedstone(state,level,pos,direction)?power:0;
    }
    @Override public boolean canConnectRedstone(BlockState state,BlockGetter level,BlockPos pos,Direction side) {
        // The querying block points towards us. Keep weak power to receivers without a visible arm.
        if(side==null)return true;
        var face=side.getOpposite();
        return connected(state,face) || level instanceof ServerLevel server && !PipeConnectionData.forSignalCables(server).at(pos).cut(face);
    }

    private static boolean isTarget(Level level,BlockPos pos,BlockState other,Direction side) {
        return other.getBlock() instanceof SignalCable || other.is(Blocks.REDSTONE_WIRE)
                || other.canRedstoneConnectTo(level,pos,side) || other.is(Blocks.REDSTONE_LAMP)
                || other.is(Blocks.PISTON) || other.is(Blocks.STICKY_PISTON);
    }

    public PipeConnections.Action toggle(ServerLevel level,BlockPos pos,Direction side) {
        var data=PipeConnectionData.forSignalCables(level);
        var own=data.at(pos);
        var next=pos.relative(side);
        var other=level.hasChunkAt(next)?level.getBlockState(next):null;
        boolean peer=other!=null && other.getBlock() instanceof SignalCable;
        boolean target=other!=null && (isTarget(level,next,other,side)||level.getSignal(next,side)>0);
        boolean enable=!connected(level.getBlockState(pos),side);
        // Some weak-power receivers (e.g. hoppers) do not advertise a redstone connection.
        // Retracting a manual arm must also stop powering the receiver behind it.
        boolean cut=!enable && other!=null && !other.isAir();
        data.put(pos,own.cut(side,cut).extended(side,enable && !target));
        if(peer){
            var opposite=side.getOpposite();
            data.put(next,data.at(next).cut(opposite,!enable).extended(opposite,false));
        }
        // Both masks must be committed before either half of a split fixed line is evaluated.
        refreshConnection(level,pos);
        if(peer)refreshConnection(level,next);
        if(target)return enable?PipeConnections.Action.RESTORED:PipeConnections.Action.CUT;
        return enable?PipeConnections.Action.EXTENDED:PipeConnections.Action.RETRACTED;
    }
    private static void refreshConnection(ServerLevel level,BlockPos pos) {
        var state=level.getBlockState(pos);
        if(!(state.getBlock() instanceof SignalCable cable))return;
        cable.tick(state,level,pos,level.random);
        // A cable can lose an output arm without changing its own power.
        if(cable.mode!=Mode.NORMAL && level.getBlockState(pos).is(cable))level.updateNeighborsAt(pos,cable);
    }

    private BlockState resolve(BlockState state, Level level, BlockPos pos) {
        int power=0;
        var data=level instanceof ServerLevel server?PipeConnectionData.forSignalCables(server):null;
        var own=data==null?PipeConnectionData.Settings.EMPTY:data.at(pos);
        for(var side:DIRECTIONS) {
            var p=pos.relative(side);
            if(own.cut(side)||!level.hasChunkAt(p)) {
                state=state.setValue(SIDES.get(side),false);
                continue;
            }
            var other=level.getBlockState(p);
            if(other.getBlock() instanceof SignalCable && data!=null && data.at(p).cut(side.getOpposite())){
                state=state.setValue(SIDES.get(side),false);
                continue;
            }
            boolean wire=other.getBlock() instanceof SignalCable || other.is(Blocks.REDSTONE_WIRE);
            int value=wire ? other.getValue(POWER)-(mode==Mode.NORMAL?1:0) : level.getSignal(p,side);
            power=Math.max(power,value);
            boolean connected=own.extended(side)||value>0||isTarget(level,p,other,side);
            state=state.setValue(SIDES.get(side),connected);
        }
        return state.setValue(POWER,Math.min(15,power));
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        var state=resolve(defaultBlockState(),ctx.getLevel(),ctx.getClickedPos());
        return mode==Mode.NORMAL ? state : state.setValue(POWER,0);
    }
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving) {
        if(!old.is(this)&&!level.isClientSide)level.scheduleTick(pos,this,1);
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
        if(!next.is(this)&&level instanceof ServerLevel server)PipeConnectionData.forSignalCables(server).remove(pos);
        super.onRemove(state,level,pos,next,moving);
    }
    @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block other,BlockPos from,boolean moving) {
        // Vanilla's neighbor updater queues cascades. Recompute on the change itself so
        // a short pulse cannot disappear before a scheduled cable tick runs.
        if(!(level instanceof ServerLevel server))return;
        if(mode!=Mode.NORMAL && other instanceof SignalCable cable && cable.mode!=Mode.NORMAL
                && level.hasChunkAt(from) && level.getBlockState(from).is(other)){
            // The network has already been powered as a unit. Only the arm can change here.
            var next=resolve(state,level,pos).setValue(POWER,state.getValue(POWER));
            if(next!=state)level.setBlock(pos,next,UPDATE_CLIENTS);
            return;
        }
        tick(state,server,pos,server.random);
    }
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        var next=resolve(state,level,pos);
        if(mode==Mode.NORMAL){
            if(next!=state)level.setBlock(pos,next,UPDATE_ALL);
            return;
        }
        // Dark lines with no local signal only need to update their connection arms.
        var shape=next.setValue(POWER,state.getValue(POWER));
        if(shape!=state)level.setBlock(pos,shape,UPDATE_CLIENTS);
        if(next.getValue(POWER)>0 || state.getValue(POWER)>0)FixedCableSignal.refresh(level,pos,this);
    }
}
