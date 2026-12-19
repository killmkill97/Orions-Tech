package dev.oriontech.neoforge.redstone;

import dev.oriontech.neoforge.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED;

public final class TimerBlock extends DirectionalGate implements EntityBlock {
    public record Settings(int period,int pulse) {
        static final Settings DEFAULT=new Settings(20,2);
        public boolean valid(){return pulse>0 && pulse<period;}
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) {
        return new Entity(pos,state);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if(level.getBlockEntity(pos) instanceof Entity timer)TimerMenu.open(player,timer);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving) {
        if(!old.is(this) && level instanceof ServerLevel server) {
            // A timer replaced at the same position must not inherit the old timer's pending edge.
            cancelPending(server,pos);
        }
    }

    private void cancelPending(ServerLevel level,BlockPos pos) {
        if(level.getBlockTicks().hasScheduledTick(pos,this))
            level.getBlockTicks().clearArea(new BoundingBox(pos));
    }

    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        if(!(level.getBlockEntity(pos) instanceof Entity timer))return;
        var settings=timer.settings;
        boolean on=!state.getValue(POWERED);
        output(state,level,pos,on);
        if(!timer.isRemoved())level.scheduleTick(pos,this,on ? settings.pulse : settings.period-settings.pulse);
    }

    public static final class Entity extends BlockEntity {
        private Settings settings=Settings.DEFAULT;

        public Entity(BlockPos pos,BlockState state) {
            super(ModBlocks.TIMER_ENTITY.get(),pos,state);
        }
        public Settings settings(){return settings;}

        @Override public void onLoad() {
            super.onLoad();
            // Chunk saves already contain the remaining delay. Only start a fresh timer if none exists.
            if(level instanceof ServerLevel server && !server.getBlockTicks().hasScheduledTick(worldPosition,getBlockState().getBlock()))
                server.scheduleTick(worldPosition,getBlockState().getBlock(),
                        getBlockState().getValue(POWERED) ? settings.pulse : settings.period);
        }
        void configure(Settings next) {
            if(!next.valid() || next.equals(settings) || !(level instanceof ServerLevel server))return;
            settings=next;
            setChanged();
            var state=getBlockState();
            var block=(TimerBlock)state.getBlock();
            block.cancelPending(server,worldPosition);
            block.output(state,server,worldPosition,false);
            server.scheduleTick(worldPosition,block,next.period);
        }
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries) {
            super.saveAdditional(tag,registries);
            tag.putInt("Period",settings.period);
            tag.putInt("Pulse",settings.pulse);
        }
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries) {
            super.loadAdditional(tag,registries);
            var saved=new Settings(tag.getInt("Period"),tag.getInt("Pulse"));
            settings=saved.valid() ? saved : Settings.DEFAULT;
        }
    }
}
