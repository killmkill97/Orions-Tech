package dev.oriontech.neoforge.pipe;

import dev.oriontech.neoforge.itempipe.ItemPipeNetworks;
import dev.oriontech.neoforge.itempipe.ItemPipeBlockEntity;
import dev.oriontech.neoforge.itempipe.RobotArmMenu;
import dev.oriontech.neoforge.itempipe.RobotArmSettings;
import dev.oriontech.neoforge.registry.ModPipes;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidStack;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;

public final class PrecisionValve extends SignalPortBlock {
    private final boolean items;

    public PrecisionValve(boolean items) {
        this.items=items;
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return canConnect(context.getLevel(),context.getClickedPos(),context.getNearestLookingDirection())
                ?super.getStateForPlacement(context):null;
    }
    public boolean canConnect(Level level,BlockPos pos,Direction outlet){
        for(var side:new Direction[]{outlet,outlet.getOpposite()}) {
            var neighbor=pos.relative(side);
            if(!level.hasChunkAt(neighbor))continue;
            var entity=level.getBlockEntity(neighbor);
            if(items && entity instanceof ItemPipeBlockEntity pipe && pipe.arm(side.getOpposite())!=null)return false;
            if(!items && entity instanceof PipeBlockEntity pipe && pipe.pump(side.getOpposite())!=null)return false;
        }
        return true;
    }
    public static boolean port(BlockState state,Direction face) {
        return state.getBlock() instanceof PrecisionValve valve && !valve.items && state.getValue(FACING).getAxis()==face.getAxis();
    }
    public static boolean itemPort(BlockState state,Direction face) {
        return state.getBlock() instanceof PrecisionValve valve && valve.items && state.getValue(FACING).getAxis()==face.getAxis();
    }
    private void invalidate(ServerLevel server,BlockPos pos){
        if(items)ItemPipeNetworks.changed(server,pos);
        else PipeNetworks.changed(server,pos);
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) {return new ValveEntity(pos,state);}
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if(player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof ValveEntity) {
            var outlet=state.getValue(FACING);
            server.openMenu(new SimpleMenuProvider((id,inv,p)->new RobotArmMenu(id,inv,pos,outlet),getName()),
                    buf->{buf.writeBlockPos(pos);buf.writeEnum(outlet);});
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block other,BlockPos from,boolean moving) {
        if(level instanceof ServerLevel server) {
            if(from.equals(pos.relative(state.getValue(FACING))))invalidate(server,pos);
            super.neighborChanged(state,level,pos,other,from,moving);
        }
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
        if(level instanceof ServerLevel server && (!next.is(this)||state.getValue(FACING)!=next.getValue(FACING)))
            invalidate(server,pos);
        super.onRemove(state,level,pos,next,moving);
    }

    public static final class Profile extends Range {
        public RobotArmSettings settings=new RobotArmSettings(ItemStack.EMPTY,0);
    }

    public static final class ValveEntity extends BlockEntity implements Receiver {
        public final Profile[] profiles=new Profile[PROFILES];
        public boolean defaultOpen;
        private int signal;
        public ValveEntity(BlockPos pos,BlockState state) {
            super(((PrecisionValve)state.getBlock()).items?ModPipes.ITEM_VALVE_ENTITY.get():ModPipes.VALVE_ENTITY.get(),pos,state);
            for(int i=0;i<PROFILES;i++)profiles[i]=new Profile();
            profiles[0].enabled=true;
        }
        public int signal(){return signal;}
        public int active() {return active(signal);}
        public int active(int signal) {return select(profiles,signal);}
        public RobotArmSettings selected() {
            int i=active();
            return i<0?null:profiles[i].settings;
        }
        public boolean items(){return ((PrecisionValve)getBlockState().getBlock()).items;}
        public boolean allows(ItemStack stack) {
            var settings=selected();
            return !isRemoved() && (settings==null?defaultOpen:settings.allows(stack));
        }
        private void settingsChanged(ServerLevel level){
            if(items())ItemPipeNetworks.valveChanged(level,worldPosition);
            else PipeNetworks.valveChanged(level,worldPosition);
        }
        public boolean allows(FluidStack fluid) {
            var settings=selected();
            return !isRemoved() && (settings==null?defaultOpen:settings.allows(fluid));
        }
        public void sample() {
            if(!(level instanceof ServerLevel server))return;
            int power=readSignal(server,worldPosition,getBlockState());
            if(power==signal)return;
            int before=active();
            signal=power;
            if(before!=active())settingsChanged(server);
        }
        public void changed() {
            setChanged();
            if(level instanceof ServerLevel server) {
                settingsChanged(server);
                server.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),UPDATE_CLIENTS);
            }
        }
        @Override public void onLoad(){
            super.onLoad();
            if(level instanceof ServerLevel server) {
                ((PrecisionValve)getBlockState().getBlock()).invalidate(server,worldPosition);
                sample();
            }
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){return saveWithoutMetadata(lookup);}
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup){
            super.saveAdditional(tag,lookup);
            tag.putBoolean("DefaultOpen",defaultOpen);
            var list=new ListTag();
            for(Profile profile:profiles){
                var row=profile.settings.save(lookup);
                row.putBoolean("Enabled",profile.enabled);
                row.putInt("Min",profile.min);
                row.putInt("Max",profile.max);
                list.add(row);
            }
            tag.put("Profiles",list);
        }
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup){
            super.loadAdditional(tag,lookup);
            defaultOpen=tag.getBoolean("DefaultOpen");
            var list=tag.getList("Profiles",Tag.TAG_COMPOUND);
            for(int i=0;i<Math.min(PROFILES,list.size());i++){
                var row=list.getCompound(i);
                var p=profiles[i];
                p.enabled=row.getBoolean("Enabled");
                p.min=Math.clamp(row.getInt("Min"),0,15);
                p.max=Math.clamp(row.getInt("Max"),p.min,15);
                p.settings=RobotArmSettings.load(row,lookup);
            }
        }
    }
}
