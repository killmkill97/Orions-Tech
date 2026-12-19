package dev.oriontech.neoforge.redstone;

import dev.oriontech.neoforge.pipe.PipeBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;

public abstract class MemoryGate extends DirectionalGate {
    private static final BooleanProperty MEMORY=BooleanProperty.create("memory");

    protected MemoryGate() {
        registerDefaultState(defaultBlockState().setValue(MEMORY,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(MEMORY);
    }
    @Override protected boolean acceptsInput(BlockState state,Direction face) {
        return face==state.getValue(HORIZONTAL_FACING).getOpposite();
    }
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving) {
        if(!old.is(this) && level instanceof ServerLevel server)capture(state,server,pos);
    }
    @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block other,BlockPos from,boolean moving) {
        if(level instanceof ServerLevel server)capture(state,server,pos);
    }
    // Capture even a one-tick pulse before the source turns off. Delay propagation to break feedback loops.
    protected void capture(BlockState state,ServerLevel level,BlockPos pos) {
        if(!state.is(this))return;
        var rear=state.getValue(HORIZONTAL_FACING).getOpposite();
        if(!level.hasChunkAt(pos.relative(rear)))return;
        var next=sample(state,level,pos,input(level,pos,rear));
        if(next!=state)level.setBlock(pos,next,UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
        if(next.getValue(MEMORY)!=next.getValue(POWERED))level.scheduleTick(pos,this,1);
    }
    protected abstract BlockState sample(BlockState state,ServerLevel level,BlockPos pos,boolean high);
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        output(state,level,pos,state.getValue(MEMORY));
    }

    public static final class Toggle extends MemoryGate {
        public Toggle() {
            registerDefaultState(defaultBlockState().setValue(TRIGGERED,false));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(TRIGGERED);
        }
        @Override protected BlockState sample(BlockState state,ServerLevel level,BlockPos pos,boolean high) {
            if(high==state.getValue(TRIGGERED))return state;
            var next=state.setValue(TRIGGERED,high);
            return high ? next.cycle(MEMORY) : next;
        }
    }

    public enum Reset implements StringRepresentable {
        LEFT, RIGHT, UP, DOWN;
        @Override public String getSerializedName(){return name().toLowerCase(java.util.Locale.ROOT);}
        public Direction face(Direction front) {
            return switch(this) {
                case LEFT -> front.getCounterClockWise();
                case RIGHT -> front.getClockWise();
                case UP -> Direction.UP;
                case DOWN -> Direction.DOWN;
            };
        }
    }

    public static final class Latch extends MemoryGate {
        public static final EnumProperty<Reset> RESET=EnumProperty.create("reset",Reset.class);
        public Latch() {
            registerDefaultState(defaultBlockState().setValue(RESET,Reset.LEFT));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(RESET);
        }
        @Override protected BlockState mirror(BlockState state,Mirror mirror) {
            var next=super.mirror(state,mirror);
            if(mirror==Mirror.NONE)return next;
            return switch(state.getValue(RESET)) {
                case LEFT -> next.setValue(RESET,Reset.RIGHT);
                case RIGHT -> next.setValue(RESET,Reset.LEFT);
                default -> next;
            };
        }
        private static Direction resetFace(BlockState state) {
            return state.getValue(RESET).face(state.getValue(HORIZONTAL_FACING));
        }
        @Override protected boolean acceptsInput(BlockState state,Direction face) {
            return super.acceptsInput(state,face) || face==resetFace(state);
        }
        @Override protected BlockState sample(BlockState state,ServerLevel level,BlockPos pos,boolean high) {
            var reset=resetFace(state);
            if(!level.hasChunkAt(pos.relative(reset)))return state;
            if(input(level,pos,reset))return state.setValue(MEMORY,false);
            return high ? state.setValue(MEMORY,true) : state;
        }
        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,
                                                            Player player,InteractionHand hand,BlockHitResult hit) {
            if(!PipeBlock.isWrench(stack))return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if(!player.mayBuild() || player.isSpectator() || !player.mayUseItemAt(pos,hit.getDirection(),stack))
                return ItemInteractionResult.FAIL;
            if(level instanceof ServerLevel server) {
                for(var reset:Reset.values()) {
                    if(reset.face(state.getValue(HORIZONTAL_FACING))!=hit.getDirection())continue;
                    if(reset!=state.getValue(RESET)) {
                        server.setBlockAndUpdate(pos,state.setValue(RESET,reset));
                        capture(server.getBlockState(pos),server,pos);
                    }
                    break;
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
    }
}
