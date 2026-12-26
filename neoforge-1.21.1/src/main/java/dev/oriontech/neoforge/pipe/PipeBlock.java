package dev.oriontech.neoforge.pipe;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import java.util.*;

public final class PipeBlock extends Block implements EntityBlock {
    public static final EnumProperty<PipePort>[] PORTS = ports();
    public static final BooleanProperty BUFFERED = BooleanProperty.create("buffered");
    private static final TagKey<Item> WRENCH = TagKey.create(Registries.ITEM, ResourceLocation.parse("c:tools/wrench"));
    private static final TagKey<Item> WRENCHES = TagKey.create(Registries.ITEM, ResourceLocation.parse("c:wrenches"));
    public final PipeMaterial material;
    public final PipeSize size;
    private final Map<Integer, VoxelShape> shapes = new HashMap<>();

    @SuppressWarnings("unchecked") private static EnumProperty<PipePort>[] ports() {
        EnumProperty<PipePort>[] result = new EnumProperty[6];
        for (Direction d : Direction.values()) result[d.ordinal()] = new ConnectionProperty(d.getName());
        return result;
    }
    // Old palettes used input/output as connected states. PipePortMigration recovers their modes.
    private static final class ConnectionProperty extends EnumProperty<PipePort> {
        ConnectionProperty(String name) {
            super(name, PipePort.class, java.util.List.of(PipePort.NONE, PipePort.AUTO));
        }

        @Override public java.util.Optional<PipePort> getValue(String name) {
            return "input".equals(name) || "output".equals(name)
                    ? java.util.Optional.of(PipePort.AUTO) : super.getValue(name);
        }
    }

    public PipeBlock(Properties properties, PipeMaterial material, PipeSize size) {
        super(properties); this.material = material; this.size = size;
        BlockState state = defaultBlockState().setValue(BUFFERED, false);
        for (var property : PORTS) state = state.setValue(property, PipePort.NONE);
        registerDefaultState(state);
    }
    public int rate() { return material.baseRate() * size.multiplier; }
    public static boolean isWrench(ItemStack stack){
        return stack.is(WRENCH)||stack.is(WRENCHES)||stack.getItem() instanceof dev.oriontech.neoforge.tool.MachineToolItem tool
            &&tool.kind()==dev.oriontech.neoforge.tool.MachineToolItem.Kind.WRENCH;
    }
    public static boolean showsConnectionGrid(Player player){
        return !player.isShiftKeyDown()&&(isWrench(player.getMainHandItem())||isWrench(player.getOffhandItem()));
    }
    /** 렌치 동작은 이벤트에서 정확히 한 번 전달한다. */
    public static void wrenchInteraction(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        ItemStack stack = player.getItemInHand(event.getHand());
        if(!isWrench(stack)){
            if(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof PipeBlock pipe) pipe.interactPump(event);
            return;
        }
        if(player.isSpectator()||!player.mayBuild()
            ||event.getUseItem()==net.neoforged.neoforge.common.util.TriState.FALSE
            ||!player.mayUseItemAt(event.getPos(),event.getFace(),stack))return;
        BlockState state = event.getLevel().getBlockState(event.getPos());
        if(state.getBlock() instanceof dev.oriontech.neoforge.optical.OpticalDataCable)return;
        if(state.getBlock() instanceof dev.oriontech.neoforge.pipe.NetworkPipe pipe){
            if(player.isShiftKeyDown()||event.getUseBlock()==net.neoforged.neoforge.common.util.TriState.FALSE)return;
            if(event.getLevel() instanceof ServerLevel server){
                var side=gridDirection(event.getPos(),event.getHitVec(),player);
                showMode(player,side,"mode.orionstech.pipe."+pipe.toggle(server,event.getPos(),side).name().toLowerCase(Locale.ROOT));
            }
        }else if(state.getBlock() instanceof dev.oriontech.neoforge.redstone.SignalCable cable){
            if(player.isShiftKeyDown()||event.getUseBlock()==net.neoforged.neoforge.common.util.TriState.FALSE)return;
            if(event.getLevel() instanceof ServerLevel server){
                var side=gridDirection(event.getPos(),event.getHitVec(),player);
                showMode(player,side,"mode.orionstech.pipe."+cable.toggle(server,event.getPos(),side).name().toLowerCase(Locale.ROOT));
            }
        }else if(state.getBlock() instanceof PipeBlock pipe){
            pipe.useItemOn(stack, state, event.getLevel(), event.getPos(), player, event.getHand(), event.getHitVec());
        }else return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }
    private void interactPump(PlayerInteractEvent.RightClickBlock event) {
        var level=event.getLevel();var pos=event.getPos();var player=event.getEntity();var stack=event.getItemStack();
        if (PipePlacementItem.matches(this, stack)) return;
        if(player.isSpectator()||!player.mayBuild()||!player.mayUseItemAt(pos,event.getFace(),stack)
                ||event.getUseBlock()==net.neoforged.neoforge.common.util.TriState.FALSE)return;
        var face=branchDirection(pos,event.getHitVec());
        var be=level.getBlockEntity(pos) instanceof PipeBlockEntity entity?entity:null;
        var state=level.getBlockState(pos);
        if(be!=null && be.pump(face)!=null && dev.oriontech.neoforge.menu.MachineInteractionRules.canOpenGui(event)) {
            if(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)
                serverPlayer.openMenu(new SimpleMenuProvider((id,inventory,p)->new dev.oriontech.neoforge.itempipe.RobotArmMenu(id,inventory,pos,face),
                        Component.translatable("gui.orionstech.pipe_pump")),buf->{buf.writeBlockPos(pos);buf.writeEnum(face);});
        } else {
            int tier=dev.oriontech.neoforge.registry.ModPipes.pumpTier(stack);
            if(tier<0||port(state,face)==PipePort.NONE||be!=null&&be.pump(face)!=null
                    ||level.hasChunkAt(pos.relative(face))&&PrecisionValve.port(level.getBlockState(pos.relative(face)),face)
                    ||event.getUseItem()==net.neoforged.neoforge.common.util.TriState.FALSE)return;
            if(level instanceof ServerLevel server) {
                if(be==null) {
                    be = new PipeBlockEntity(pos, state);
                    server.setBlockEntity(be);
                }
                be.attach(face,stack,tier);
                PipeConnections.apply(server,pos);
                if(!player.isCreative())stack.shrink(1);
            }
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }
    public String id() { return material.id() + "_" + size.id + "_fluid_pipe"; }
    public static PipePort port(BlockState state, Direction direction) { return state.getValue(PORTS[direction.ordinal()]); }
    public static boolean extracting(ServerLevel level, BlockPos pos, BlockState state) {
        if (!state.getValue(BUFFERED)) return false;
        var settings = PipeConnectionData.get(level).at(pos);
        for (var d : Direction.values()) {
            if (settings.mode(d, PipePort.AUTO) == PipePort.INPUT && port(state, d) != PipePort.NONE) return true;
        }
        return false;
    }
    @Override protected MapCodec<? extends Block> codec() { return simpleCodec(p -> new PipeBlock(p, material, size)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PORTS).add(BUFFERED);
    }
    public boolean needsBlockEntity(BlockState state) { return state.getValue(BUFFERED); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return needsBlockEntity(state) ? new PipeBlockEntity(pos, state) : null;
    }
    public static boolean connects(Level level, BlockPos pos, Direction direction) {
        BlockPos other = pos.relative(direction);
        return level.hasChunkAt(other) && (PrecisionValve.port(level.getBlockState(other),direction)||level.getBlockState(other).getBlock() instanceof PipeBlock
                || level.getCapability(Capabilities.FluidHandler.BLOCK, other, direction.getOpposite()) != null);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return PipePlacementItem.initialState(this, context);
    }
    @Override protected BlockState updateShape(BlockState state, Direction direction, BlockState other,
            LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        if(!(level instanceof ServerLevel server))return state;
        return PipeConnections.refreshed(server,pos,state);
    }
    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (level instanceof ServerLevel server) {
            if (!old.is(this) && !moved) PipePlacementItem.placed(server,pos,state);
            PipeConnections.apply(server,pos);
        }
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (level instanceof ServerLevel server) PipeNetworks.changed(server, pos);
        if(!state.is(next.getBlock())&&level instanceof ServerLevel server){
                PipePlacementItem.removed(server,pos,this);
                var data = PipeConnectionData.get(server);
                boolean marked = PipePort.marked(data.at(pos).modes());
                data.remove(pos);
                if (marked) PipePortSync.changed(server, pos, 0);
            }
        if (!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof PipeBlockEntity pipe) { pipe.dropPumps(); pipe.discard(); }
        super.onRemove(state, level, pos, next, moved);
    }
    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor,
            BlockPos neighborPos, boolean moved) {
        if (level instanceof ServerLevel server) PipeConnections.apply(server,pos);
    }
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,net.minecraft.util.RandomSource random){PipeConnections.apply(level,pos);}
    public static Direction gridDirection(BlockPos pos,BlockHitResult hit,Player player){
        return dev.gridengineering.wire.WireConnectionGrid.directionForHit(pos,hit.getLocation(),hit.getDirection(),player.getDirection());
    }
    public static void showMode(Player player,Direction direction,String key){
        player.displayClientMessage(Component.translatable("message.orionstech.pipe.mode",
                Component.translatable("direction.orionstech."+direction.getName()),Component.translatable(key)),true);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level level,
            BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if(!isWrench(held))return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        Direction direction = player.isShiftKeyDown()?branchDirection(pos,hit):gridDirection(pos,hit,player);
        if (!level.isClientSide) {
            String message;
            if(player.isShiftKeyDown()){
                var next=PipeConnections.cycleMode((ServerLevel)level,pos,direction);message=next.translationKey();
            }else message="mode.orionstech.pipe."+PipeConnections.toggle((ServerLevel)level,pos,direction).name().toLowerCase(java.util.Locale.ROOT);
            showMode(player,direction,message);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
    private Direction branchDirection(BlockPos pos, BlockHitResult hit) {
        double x = hit.getLocation().x - pos.getX() - .5;
        double y = hit.getLocation().y - pos.getY() - .5;
        double z = hit.getLocation().z - pos.getZ() - .5;
        double half = size.pixels / 32.0;
        if (Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z))) <= half + .001) return hit.getDirection();
        if (Math.abs(x) >= Math.abs(y) && Math.abs(x) >= Math.abs(z)) return x < 0 ? Direction.WEST : Direction.EAST;
        if (Math.abs(y) >= Math.abs(z)) return y < 0 ? Direction.DOWN : Direction.UP;
        return z < 0 ? Direction.NORTH : Direction.SOUTH;
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if(context instanceof EntityCollisionContext entity&&entity.getEntity() instanceof Player player
            &&(showsConnectionGrid(player)||PipePlacementItem.showsGrid(this,player)))return Shapes.block();
        return physicalShape(state);
    }
    @Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context){return physicalShape(state);}
    private VoxelShape physicalShape(BlockState state){
        int mask = 0;
        for (Direction d : Direction.values()) if (port(state, d) != PipePort.NONE) mask |= 1 << d.ordinal();
        return shapes.computeIfAbsent(mask, this::shape);
    }
    private VoxelShape shape(int mask) {
        double a = (16 - size.pixels) / 2.0, b = 16 - a;
        VoxelShape result = box(a, a, a, b, b, b);
        for (Direction d : Direction.values()) if ((mask & 1 << d.ordinal()) != 0) {
            result = Shapes.or(result, switch (d) {
                case DOWN -> box(a, 0, a, b, a, b); case UP -> box(a, b, a, b, 16, b);
                case NORTH -> box(a, a, 0, b, b, a); case SOUTH -> box(a, a, b, b, b, 16);
                case WEST -> box(0, a, a, a, b, b); case EAST -> box(b, a, a, 16, b, b);
            });
        }
        return result;
    }
    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> text, TooltipFlag flag) {
        text.add(Component.translatable("tooltip.orionstech.pipe.rate", rate()));
        text.add(Component.translatable("tooltip.orionstech.pipe.temperature", material.maximumCelsius()));
        text.add(Component.translatable("tooltip.orionstech.pipe.wrench"));
    }
}
