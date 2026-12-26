package dev.oriontech.neoforge.itempipe;

import com.mojang.serialization.MapCodec;
import dev.oriontech.neoforge.pipe.*;
import dev.oriontech.neoforge.pipe.PipeBlock;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import java.util.*;

public final class ItemPipeBlock extends Block implements EntityBlock {
    public static final EnumProperty<PipePort>[] PORTS=PipeBlock.PORTS;
    public static final BooleanProperty CONTROL=BooleanProperty.create("control");
    public final ItemPipeMaterial material;
    public final PipeSize size;
    private final VoxelShape[] shapes=new VoxelShape[64];
    public ItemPipeBlock(Properties properties,ItemPipeMaterial material,PipeSize size){
        super(properties);this.material=material;this.size=size;
        var state=defaultBlockState().setValue(CONTROL,false);for(var p:PORTS)state=state.setValue(p,PipePort.NONE);registerDefaultState(state);
    }
    public int rate(){return material.baseCount()*size.multiplier;}
    public static PipePort port(BlockState state,Direction direction){return state.getValue(PORTS[direction.ordinal()]);}
    public static boolean extracting(ServerLevel level, BlockPos pos, BlockState state) {
        if (!state.getValue(CONTROL)) return false;
        var settings = ItemPipeConnectionData.get(level).at(pos);
        for (var d : Direction.values()) {
            if (settings.mode(d, PipePort.AUTO) == PipePort.INPUT && port(state, d) != PipePort.NONE) return true;
        }
        return false;
    }
    public boolean needsBlockEntity(BlockState state){return state.getValue(CONTROL);}
    @Override protected MapCodec<? extends Block> codec(){return simpleCodec(p->new ItemPipeBlock(p,material,size));}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){builder.add(PORTS).add(CONTROL);}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return needsBlockEntity(state)?new ItemPipeBlockEntity(pos,state):null;}
    public static boolean connects(Level level,BlockPos pos,Direction d){return ItemPipeConnections.hasTarget(level,pos,d);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext context){
        return PipePlacementItem.initialState(this,context);
    }
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moved){
        super.onPlace(state,level,pos,old,moved);
        if(level instanceof ServerLevel server){
            if(!old.is(this) && !moved) PipePlacementItem.placed(server,pos,state);
            ItemPipeConnections.apply(server,pos);
            ItemPipeNetworks.changed(server,pos);
        }
    }
    @Override protected BlockState updateShape(BlockState state,Direction d,BlockState other,LevelAccessor level,BlockPos pos,BlockPos next){return level instanceof ServerLevel server?ItemPipeConnections.refreshed(server,pos,state):state;}
    @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block neighbor,BlockPos other,boolean moved){if(level instanceof ServerLevel server){ItemPipeConnections.apply(server,pos);ItemPipeNetworks.changed(server,pos);}}
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,net.minecraft.util.RandomSource random){ItemPipeConnections.apply(level,pos);}
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moved){
        if(level instanceof ServerLevel server){
            ItemPipeNetworks.changed(server,pos);
            if(!state.is(next.getBlock())){
                PipePlacementItem.removed(server,pos,this);
                var data = ItemPipeConnectionData.get(server);
                boolean marked = PipePort.marked(data.at(pos).modes());
                data.remove(pos);
                if (marked) PipePortSync.changed(server, pos, 0);
                if(level.getBlockEntity(pos) instanceof ItemPipeBlockEntity be)be.dropContents();
            }
        }
        super.onRemove(state,level,pos,next,moved);
    }
    public Direction branch(BlockPos pos,BlockHitResult hit){
        double x=hit.getLocation().x-pos.getX()-.5,y=hit.getLocation().y-pos.getY()-.5,z=hit.getLocation().z-pos.getZ()-.5;
        if(Math.max(Math.abs(x),Math.max(Math.abs(y),Math.abs(z)))<=size.pixels/32D+.001)return hit.getDirection();
        if(Math.abs(x)>=Math.abs(y)&&Math.abs(x)>=Math.abs(z))return x<0?Direction.WEST:Direction.EAST;
        if(Math.abs(y)>=Math.abs(z))return y<0?Direction.DOWN:Direction.UP;return z<0?Direction.NORTH:Direction.SOUTH;
    }
    public static void interact(PlayerInteractEvent.RightClickBlock event){
        var player=event.getEntity();var level=event.getLevel();var pos=event.getPos();var stack=event.getItemStack();
        if(!(level.getBlockState(pos).getBlock() instanceof ItemPipeBlock pipe)||player.isSpectator()||!player.mayBuild()||!player.mayUseItemAt(pos,event.getFace(),stack)||event.getUseBlock()==net.neoforged.neoforge.common.util.TriState.FALSE)return;
        if(PipePlacementItem.matches(pipe,stack))return;
        var face=pipe.branch(pos,event.getHitVec());boolean handled=false;
        if(PipeBlock.isWrench(stack)&&event.getUseItem()!=net.neoforged.neoforge.common.util.TriState.FALSE){
            face=player.isShiftKeyDown()?face:PipeBlock.gridDirection(pos,event.getHitVec(),player);
            if(level instanceof ServerLevel server){
                String key=player.isShiftKeyDown()?"mode.orionstech.item_pipe."+ItemPipeConnections.cycleMode(server,pos,face).name().toLowerCase(Locale.ROOT):"mode.orionstech.pipe."+ItemPipeConnections.toggle(server,pos,face).name().toLowerCase(Locale.ROOT);
                PipeBlock.showMode(player,face,key);
            }handled=true;
        }else{
            var be=level.getBlockEntity(pos) instanceof ItemPipeBlockEntity b?b:null;
            int tier=dev.oriontech.neoforge.registry.ModItemPipes.armTier(stack);
            if(tier>=0 && level.hasChunkAt(pos.relative(face)) &&
                    dev.oriontech.neoforge.pipe.PrecisionValve.itemPort(level.getBlockState(pos.relative(face)),face))return;
            if(tier>=0&&(be==null||be.arm(face)==null)&&port(level.getBlockState(pos),face)!=PipePort.NONE){
                if(level instanceof ServerLevel server){
                    if (be == null) {
                        be = new ItemPipeBlockEntity(pos, level.getBlockState(pos));
                        server.setBlockEntity(be);
                    }
                    be.attach(face,stack,tier);
                    ItemPipeConnections.apply(server,pos);
                    if(!player.isCreative())stack.shrink(1);
                }handled=true;
            }else if(be!=null&&be.arm(face)!=null&&dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)){
                if(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer){final Direction selected=face;serverPlayer.openMenu(new SimpleMenuProvider((id,inventory,p)->new RobotArmMenu(id,inventory,pos,selected),Component.translatable("gui.orionstech.robot_arm")),buffer->{buffer.writeBlockPos(pos);buffer.writeEnum(selected);});}handled=true;
            }
        }
        if(handled){event.setCanceled(true);event.setCancellationResult(InteractionResult.SUCCESS);}
    }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context){
        if(context instanceof EntityCollisionContext c&&c.getEntity() instanceof Player p
                &&(PipeBlock.showsConnectionGrid(p)||PipePlacementItem.showsGrid(this,p)))return Shapes.block();
        return physical(state);
    }
    @Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context){return physical(state);}
    private VoxelShape physical(BlockState state){int mask=0;for(var d:Direction.values())if(port(state,d)!=PipePort.NONE)mask|=1<<d.ordinal();if(shapes[mask]!=null)return shapes[mask];double a=(16-size.pixels)/2D,b=16-a;var shape=box(a,a,a,b,b,b);for(var d:Direction.values())if((mask&1<<d.ordinal())!=0)shape=Shapes.or(shape,switch(d){case DOWN->box(a,0,a,b,a,b);case UP->box(a,b,a,b,16,b);case NORTH->box(a,a,0,b,b,a);case SOUTH->box(a,a,b,b,b,16);case WEST->box(0,a,a,a,b,b);case EAST->box(b,a,a,16,b,b);});return shapes[mask]=shape;}
    @Override public void appendHoverText(ItemStack stack,Item.TooltipContext context,List<Component> lines,TooltipFlag flag){lines.add(Component.translatable("tooltip.orionstech.item_pipe.rate",rate()));lines.add(Component.translatable("tooltip.orionstech.item_pipe.wrench"));}
}
