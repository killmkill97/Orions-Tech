package dev.oriontech.neoforge.wormhole;

import dev.oriontech.neoforge.registry.ModWormholes;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class WormholeBlockEntity extends BlockEntity {
    private static final java.util.Set<WormholeBlockEntity> CLIENT=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private WormholeData.End end,peer;private boolean ready;private long portMask;
    public static java.util.Set<WormholeBlockEntity> clientInstances(){return java.util.Collections.unmodifiableSet(CLIENT);}
    public boolean ready(){return ready;}public long portMask(){return portMask;}
    public void topology(boolean ready,long mask){if(this.ready==ready&&portMask==mask)return;this.ready=ready;portMask=mask;setChanged();if(level!=null)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);}
    public WormholeBlockEntity(BlockPos pos,BlockState state){super(ModWormholes.ENTITY.get(),pos,state);}
    public WormholeData.End end(){return end;}
    public WormholeData.End peer(){return peer;}
    public void bind(WormholeData.End end,WormholeData.End peer){if(java.util.Objects.equals(this.end,end)&&java.util.Objects.equals(this.peer,peer))return;this.end=end;this.peer=peer;setChanged();if(level!=null)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);}
    @Override public void onLoad(){super.onLoad();if(level!=null&&level.isClientSide)CLIENT.add(this);if(level instanceof net.minecraft.server.level.ServerLevel server)WormholeRuntime.loaded(server,this);}
    @Override public void setRemoved(){CLIENT.remove(this);if(level instanceof net.minecraft.server.level.ServerLevel server)WormholeRuntime.unloaded(server,this);super.setRemoved();}
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries){super.saveAdditional(tag,registries);tag.putBoolean("Ready",ready);tag.putLong("PortMask",portMask);if(end!=null)tag.put("End",WormholeData.encode(end));if(peer!=null)tag.put("Peer",WormholeData.encode(peer));}
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries){super.loadAdditional(tag,registries);ready=tag.getBoolean("Ready");portMask=tag.getLong("PortMask");end=WormholeData.decode(tag.getCompound("End"));peer=WormholeData.decode(tag.getCompound("Peer"));}
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries){return saveWithoutMetadata(registries);}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
}
