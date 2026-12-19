package dev.oriontech.neoforge.transformer;
import com.mojang.serialization.MapCodec;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.registry.ModTransformers;
import net.minecraft.core.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import org.jetbrains.annotations.Nullable;

public final class TransformerBlock extends BaseEntityBlock {
 public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING,OUTPUT=DirectionProperty.create("output");
 public static final BooleanProperty STEP_UP=BooleanProperty.create("step_up");
 private final PowerTier tier;private final int amps;
 public TransformerBlock(Properties p,PowerTier tier,int amps){super(p);this.tier=tier;this.amps=amps;registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH).setValue(OUTPUT,Direction.SOUTH).setValue(STEP_UP,false));}
 public PowerTier tier(){return tier;}public PowerTier highTier(){return PowerTier.values()[tier.ordinal()+1];}public int amps(){return amps;}
 @Override protected MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(p->new TransformerBlock(p,tier,amps));}
 @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING,OUTPUT,STEP_UP);}
 public static boolean adjacent(LevelReader level,BlockPos pos){for(var d:Direction.values()){var p=pos.relative(d);if (!level.hasChunkAt(p)) continue;
   var neighbor = level.getBlockState(p).getBlock();
   if (neighbor instanceof TransformerBlock || neighbor instanceof dev.oriontech.neoforge.diode.DiodeBlock) return true;}return false;}
 @Override public BlockState getStateForPlacement(BlockPlaceContext c){
  if(adjacent(c.getLevel(),c.getClickedPos()))return null;
  var front=c.getHorizontalDirection().getOpposite();return defaultBlockState().setValue(FACING,front).setValue(OUTPUT,front.getOpposite());
 }
 @Override protected boolean canSurvive(BlockState s,LevelReader level,BlockPos pos){return !adjacent(level,pos);}
 @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
 @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new TransformerBlockEntity(ModTransformers.ENTITY.get(),p,s);}
 @Override protected void neighborChanged(BlockState s,Level level,BlockPos p,Block block,BlockPos other,boolean piston){if(!level.isClientSide&&level.getBlockEntity(p) instanceof TransformerBlockEntity be)be.refreshAdjacent();}
 @Override protected void onPlace(BlockState s,Level level,BlockPos p,BlockState old,boolean piston){super.onPlace(s,level,p,old,piston);if(!level.isClientSide&&level.getBlockEntity(p) instanceof TransformerBlockEntity be)be.refreshAdjacent();}
 @Override protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING))).setValue(OUTPUT,r.rotate(s.getValue(OUTPUT)));}
 @Override protected BlockState mirror(BlockState s,Mirror m){return s.setValue(FACING,m.mirror(s.getValue(FACING))).setValue(OUTPUT,m.mirror(s.getValue(OUTPUT)));}
}
