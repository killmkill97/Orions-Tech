package dev.oriontech.neoforge.wormhole;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

/** 27칸 중 중앙에만 BE를 둔다. 나머지는 충돌 없는 접점/점유 블록이다. */
public final class WormholeBlock extends Block implements EntityBlock {
    public static final IntegerProperty X=IntegerProperty.create("offset_x",0,4),Y=IntegerProperty.create("offset_y",0,4),Z=IntegerProperty.create("offset_z",0,4);
    public static final IntegerProperty RADIUS=IntegerProperty.create("radius",0,2);
    public WormholeBlock(Properties properties){super(properties);registerDefaultState(stateDefinition.any().setValue(X,2).setValue(Y,2).setValue(Z,2).setValue(RADIUS,1));}
    public static BlockPos center(BlockState state,BlockPos pos){return pos.offset(2-state.getValue(X),2-state.getValue(Y),2-state.getValue(Z));}
    public static boolean central(BlockState state){return state.getValue(X)==2&&state.getValue(Y)==2&&state.getValue(Z)==2;}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){builder.add(X,Y,Z,RADIUS);}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return central(state)?new WormholeBlockEntity(pos,state):null;}
    @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.INVISIBLE;}
    @Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context){return Shapes.empty();}
    @Override public PushReaction getPistonPushReaction(BlockState state){return PushReaction.BLOCK;}
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moved){
        if(!state.is(next.getBlock())&&level instanceof ServerLevel server)WormholeRuntime.destroy(server,center(state,pos),true);
        super.onRemove(state,level,pos,next,moved);
    }
    @Override public BlockState playerWillDestroy(Level level,BlockPos pos,BlockState state,Player player){
        if(level instanceof ServerLevel server)WormholeRuntime.destroy(server,center(state,pos),!player.isCreative());
        return super.playerWillDestroy(level,pos,state,player);
    }
    @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block block,BlockPos from,boolean moved){if(level instanceof ServerLevel server)WormholeRuntime.changed(server,center(state,pos));}
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random){
        var address=new WormholeData.Address(level.dimension().location(),center(state,pos));
        if(WormholeData.get(level).at(address)==null)level.removeBlock(pos,false);
    }
    @Override protected BlockState updateShape(BlockState state,Direction direction,BlockState next,LevelAccessor level,BlockPos pos,BlockPos nextPos){level.scheduleTick(pos,this,1);return state;}
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,Player player,InteractionHand hand,BlockHitResult hit){
        if(dev.oriontech.neoforge.pipe.PipeBlock.isWrench(stack)){
            if(level instanceof ServerLevel server)WormholeRuntime.rotate(server,center(state,pos),player,hit.getDirection());
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
}
