package dev.oriontech.neoforge.pipe;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

/** Six-sided connection geometry and wrench controls shared by pressure and heat pipes. */
public abstract class NetworkPipe extends Block {
    private static final Map<Direction,BooleanProperty> SIDES = net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION;
    public static final Direction[] FACES = Direction.values();
    private static final VoxelShape[] SHAPES = new VoxelShape[64];
    static {
        for (int mask=0; mask<64; mask++) {
            var shape=box(4,4,4,12,12,12);
            for (var d:FACES) if ((mask & 1<<d.ordinal())!=0) {
                int x=d.getStepX()*4, y=d.getStepY()*4, z=d.getStepZ()*4;
                shape=Shapes.or(shape,box(4+x,4+y,4+z,12+x,12+y,12+z));
            }
            SHAPES[mask]=shape.optimize();
        }
    }

    protected NetworkPipe() {
        super(Properties.of().strength(1.5F,4F).sound(SoundType.METAL).noOcclusion());
        var state=defaultBlockState();
        for (var side:SIDES.values()) state=state.setValue(side,false);
        registerDefaultState(state);
    }

    protected abstract PipeConnectionData connections(ServerLevel level);
    protected abstract boolean terminal(BlockState state, Direction face);
    protected abstract void changed(ServerLevel level, BlockPos pos);

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        SIDES.values().forEach(builder::add);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (!(asItem() instanceof PipePlacementItem)) return super.getStateForPlacement(context);
        var source = PipePlacementItem.source(this, context);
        return source == null ? defaultBlockState() : defaultBlockState().setValue(SIDES.get(source), true);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
            BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (PipePlacementItem.matches(this, stack)) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext ctx) {
        if (ctx instanceof EntityCollisionContext entity && entity.getEntity() instanceof Player player
                && (PipeBlock.showsConnectionGrid(player) || PipePlacementItem.showsGrid(this, player))) return Shapes.block();
        return getCollisionShape(state,level,pos,ctx);
    }
    @Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext ctx) {
        int mask=0;
        for (var d:FACES) if (connected(state,d)) mask|=1<<d.ordinal();
        return SHAPES[mask];
    }
    public static boolean connected(BlockState state,Direction side) { return state.getValue(SIDES.get(side)); }

    public boolean linked(ServerLevel level,BlockPos pos,Direction side,PipeConnectionData data) {
        var next=pos.relative(side);
        if (data.at(pos).cut(side) || !level.hasChunkAt(next)) return false;
        var other=level.getBlockState(next);
        return other.getBlock()==this ? !data.at(next).cut(side.getOpposite())
                : terminal(other,side.getOpposite());
    }

    public PipeConnections.Action toggle(ServerLevel level,BlockPos pos,Direction side) {
        var data=connections(level);
        var next=pos.relative(side);
        boolean peer=level.hasChunkAt(next) && level.getBlockState(next).getBlock()==this;
        boolean cut=linked(level,pos,side,data);
        data.put(pos,data.at(pos).cut(side,cut));
        if (peer) data.put(next,data.at(next).cut(side.getOpposite(),cut));
        refresh(level,pos,data);
        if (peer) refresh(level,next,data);
        changed(level,pos);
        return cut?PipeConnections.Action.CUT:PipeConnections.Action.RESTORED;
    }

    public void refresh(ServerLevel level,BlockPos pos,PipeConnectionData data) {
        var state=level.getBlockState(pos);
        if (!state.is(this)) return;
        var next=state;
        for (var d:FACES) next=next.setValue(SIDES.get(d),linked(level,pos,d,data));
        if (state!=next) level.setBlock(pos,next,Block.UPDATE_CLIENTS);
    }
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving) {
        if (level instanceof ServerLevel server && !old.is(this)) {
            if (!moving && asItem() instanceof PipePlacementItem) PipePlacementItem.placed(server,pos,state);
            level.scheduleTick(pos,this,1);
            changed(server,pos);
        }
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
        if (level instanceof ServerLevel server && !next.is(this)) {
            if (asItem() instanceof PipePlacementItem) PipePlacementItem.removed(server,pos,this);
            connections(server).remove(pos);
            changed(server,pos);
        }
        super.onRemove(state,level,pos,next,moving);
    }
    @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block block,BlockPos from,boolean moving) {
        if (level instanceof ServerLevel server) {
            level.scheduleTick(pos,this,1);
            if (block==this) changed(server,pos);
        }
    }
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        refresh(level,pos,connections(level));
    }
}
