package dev.oriontech.neoforge.redstone;

import com.mojang.serialization.MapCodec;
import dev.kmutliblock.block.entity.CasingCamouflagedHatchBlockEntity;
import dev.oriontech.neoforge.registry.ModBlocks;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.BlockHitResult;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;

public final class ControlHatch extends BaseEntityBlock {
    public ControlHatch(Properties properties){
        super(properties.isRedstoneConductor((s,l,p)->false));
        registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH));
    }
    @Override protected MapCodec<ControlHatch> codec(){return simpleCodec(ControlHatch::new);}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){builder.add(FACING);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){
        return defaultBlockState().setValue(FACING,ctx.getNearestLookingDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
    @Override protected BlockState mirror(BlockState s,Mirror m){return s.rotate(m.getRotation(s.getValue(FACING)));}
    @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new Entity(p,s);}
    @Override protected boolean isSignalSource(BlockState s){return true;}
    @Override public boolean canConnectRedstone(BlockState s,BlockGetter level,BlockPos p,Direction side){
        return side==s.getValue(FACING).getOpposite();
    }
    @Override protected int getSignal(BlockState s,BlockGetter level,BlockPos p,Direction side){
        if(side!=s.getValue(FACING).getOpposite())return 0;
        // Dust may query a hatch whose chunk is already being removed.
        BlockEntity entity;
        if(level instanceof ServerLevel server){
            var chunk=server.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4);
            entity=chunk==null?null:chunk.getBlockEntities().get(p);
        }else entity=level.getBlockEntity(p);
        return entity instanceof Entity hatch && !hatch.isRemoved() && hatch.owner!=null
                && !hatch.owner.isRemoved()?hatch.control.strength():0;
    }
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random){
        // A port in another chunk can outlive its controller. Notify only its loaded output.
        if(level.getBlockEntity(pos) instanceof Entity hatch && hatch.owner==null){
            var output=pos.relative(state.getValue(FACING));
            if(level.hasChunkAt(output))level.neighborChanged(output,this,pos);
        }
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level level,BlockPos pos,Player player,BlockHitResult hit){
        if(level.getBlockEntity(pos) instanceof Entity hatch)ControlMenu.open(player,hatch,s.getValue(FACING),hatch.control);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static final class Entity extends CasingCamouflagedHatchBlockEntity {
        public Control control=new Control();
        private BlockEntity owner;
        BusStock buses=BusStock.EMPTY;
        public Entity(BlockPos pos,BlockState s){super(ModBlocks.REDSTONE_ENTITY.get(),pos,s);}
        public BlockEntity controller(){return owner;}
        public boolean available(BlockEntity host){return owner==null || owner==host || owner.isRemoved();}
        public void bind(BlockEntity host){
            if(owner==host || !available(host))return;
            owner=host;
            if(control.emitting())changed();
        }
        void release(BlockEntity host,boolean unloading){
            if(owner!=host)return;
            boolean wasEmitting=control.emitting();
            owner=null;
            buses=BusStock.EMPTY;
            control.reset();
            if(isRemoved() || !(level instanceof ServerLevel server) || !server.getServer().isRunning())return;
            if(unloading){
                // Never dirty or query a departing chunk from LevelChunk.clearAllBlockEntities.
                if(wasEmitting && ChunkPos.asLong(worldPosition)!=ChunkPos.asLong(host.getBlockPos())
                        && server.hasChunkAt(worldPosition))
                    server.scheduleTick(worldPosition,getBlockState().getBlock(),1);
            }else if(wasEmitting)changed();
            else setChanged();
        }
        public boolean powered(BlockEntity host){
            if(owner!=host || !control.settings().input())return false;
            var side=getBlockState().getValue(FACING);
            var source=worldPosition.relative(side);
            return level.hasChunkAt(source)&&level.getSignal(source,side)>0;
        }
        public void sample(BlockEntity host,Control.Sample state){
            if(owner!=host || isRemoved())return;
            boolean signal=control.update(state,ControlSensors.of(host));
            if(control.updateStock(this) || signal)changed();
        }
        public void changed(){
            if(isRemoved() || !(level instanceof ServerLevel server) || !server.getServer().isRunning())return;
            setChanged();
            server.updateNeighborsAt(worldPosition,getBlockState().getBlock());
        }
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registry){
            super.saveAdditional(tag,registry);tag.put("Control",control.save());
        }
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registry){
            super.loadAdditional(tag,registry);control=Control.load(tag.getCompound("Control"));
        }
    }
}
