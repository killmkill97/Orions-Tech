package dev.oriontech.neoforge.redstone;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

public final class LogicGate extends DirectionalGate {
    public enum Op {
        NOT, AND, OR, XOR;
        public boolean evaluate(boolean a,boolean b) {
            return switch(this) {
                case NOT -> !a;
                case AND -> a && b;
                case OR -> a || b;
                case XOR -> a ^ b;
            };
        }
    }
    private final Op op;
    public LogicGate(Op op) {
        this.op=op;
    }
    @Override protected boolean acceptsInput(BlockState state,Direction face) {
        var front=state.getValue(HORIZONTAL_FACING);
        return op==Op.NOT ? face==front.getOpposite() : face.getAxis().isHorizontal() && face.getAxis()!=front.getAxis();
    }
    @Override protected void onPlace(BlockState s,Level level,BlockPos pos,BlockState old,boolean moving) {
        if(!old.is(this)&&!level.isClientSide)level.scheduleTick(pos,this,1);
    }
    @Override protected void neighborChanged(BlockState s,Level level,BlockPos pos,Block other,BlockPos from,boolean moving) {
        if(!level.isClientSide)level.scheduleTick(pos,this,1);
    }
    @Override protected void tick(BlockState s,ServerLevel level,BlockPos pos,RandomSource random) {
        var front=s.getValue(HORIZONTAL_FACING);
        boolean value=op==Op.NOT ? !input(level,pos,front.getOpposite())
                : op.evaluate(input(level,pos,front.getClockWise()),input(level,pos,front.getCounterClockWise()));
        output(s,level,pos,value);
    }
}
