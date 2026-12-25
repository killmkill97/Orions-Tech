package dev.oriontech.neoforge.me;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.*;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.*;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.util.*;

public final class MeDevicePackets {
    public static final int CLEAR_FILTERS = 6;
    private static final int ALL_GHOSTS = -1;
    public record Edit(int menu,UUID session,int slot,int action,long amount,CompoundTag key) implements CustomPacketPayload {
        public static final Type<Edit> TYPE=new Type<>(ResourceLocation.parse("orionstech:me_edit"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Edit> CODEC=StreamCodec.of((b,p)->{b.writeVarInt(p.menu);b.writeUUID(p.session);b.writeVarInt(p.slot);b.writeVarInt(p.action);b.writeVarLong(p.amount);b.writeNbt(p.key);},b->new Edit(b.readVarInt(),b.readUUID(),b.readVarInt(),b.readVarInt(),b.readVarLong(),b.readNbt()));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Sync(int menu,UUID session,int slot,CompoundTag data,boolean online,boolean absorb,boolean fixed) implements CustomPacketPayload {
        public static final Type<Sync> TYPE=new Type<>(ResourceLocation.parse("orionstech:me_sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Sync> CODEC=StreamCodec.of((b,p)->{b.writeVarInt(p.menu);b.writeUUID(p.session);b.writeVarInt(p.slot);b.writeNbt(p.data);b.writeBoolean(p.online);b.writeBoolean(p.absorb);b.writeBoolean(p.fixed);},b->new Sync(b.readVarInt(),b.readUUID(),b.readVarInt(),b.readNbt(),b.readBoolean(),b.readBoolean(),b.readBoolean()));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public static void register(RegisterPayloadHandlersEvent event){var r=event.registrar("1");r.playToServer(Edit.TYPE,Edit.CODEC,(p,c)->c.enqueueWork(()->{
        var player=c.player();if(!(player.containerMenu instanceof MeDeviceMenu m)||m.containerId!=p.menu||!m.session.equals(p.session)||!m.stillValid(player)||p.slot<0||p.slot>=(m.kind==MeHatches.Kind.PATTERN?18:MeBuffer.TYPES)||p.key==null)return;
        if(p.action==5){if(m.kind!=MeHatches.Kind.PATTERN&&(p.amount==0||p.amount==1))m.page=(int)p.amount;return;}
        // Page selection is local to the viewer. Every other action mutates shared state.
        if (player.isSpectator()) return;
        var d=m.device.data();if(d==null)return;
        if(p.action==0&&m.page==0&&m.kind!=MeHatches.Kind.PATTERN){MeKey key=null;if(!p.key.isEmpty()){try{key=MeKey.load(p.key,player.registryAccess());}catch(RuntimeException ignored){return;}if(key==null||key.isFluid()!=m.kind.fluid()||!safe(key,player.registryAccess()))return;}if(key!=null)for(int i=0;i<MeBuffer.TYPES;i++)if(i!=p.slot&&key.equals(d.ghosts[i]))return;d.ghosts[p.slot]=key;d.unresolvedGhosts[p.slot]=null;}
        else if (p.action == CLEAR_FILTERS && m.page == 0 && m.kind != MeHatches.Kind.PATTERN) {
            Arrays.fill(d.ghosts, null);
            Arrays.fill(d.unresolvedGhosts, null);
            // Normal ME sync sends one slot every two ticks. Clear just the ghost keys in one message.
            VIEWERS.forEach((viewer, state) -> {
                if (!(viewer.containerMenu instanceof MeDeviceMenu open) || open.device != m.device
                        || !open.session.equals(state.session)) return;
                for (var view : state.last) if (view != null) view.remove("ghost");
                PacketDistributor.sendToPlayer(viewer, new Sync(open.containerId, open.session,
                        ALL_GHOSTS, new CompoundTag(), false, false, false));
            });
        }
        else if(p.action==1&&m.page==0&&m.kind.input())d.targets[p.slot]=Math.clamp(p.amount,0,m.kind.fluid()?64000:4096);
        else if(p.action==2&&m.kind==MeHatches.Kind.PATTERN&&!m.device.fixedOutputs()){
            boolean absorb=p.amount!=0;
            if(d.absorb!=absorb){d.absorb=absorb;m.device.structuralFieldsChanged();}
        }
        else if(p.action==4&&m.page==1&&m.kind.fluid()&&player instanceof ServerPlayer serverPlayer)withdrawFluidBucket(serverPlayer,m.device,p.slot);
        else return;m.device.changed();
    }));
        r.playToClient(Sync.TYPE, Sync.CODEC, (p,c) -> c.enqueueWork(() -> {
            if (!(c.player().containerMenu instanceof MeDeviceMenu m) || m.containerId != p.menu
                    || !m.session.equals(p.session)) return;
            if (p.slot == ALL_GHOSTS) {
                for (var view : m.views) view.remove("ghost");
            } else if (p.slot >= 0 && p.slot < m.views.length) {
                m.views[p.slot] = p.data;
                m.online = p.online;
                m.absorb = p.absorb;
                m.fixed = p.fixed;
            }
        }));
    }
    public static boolean safe(MeKey key,net.minecraft.core.RegistryAccess registry){if(!key.isFluid())return dev.oriontech.neoforge.voidstorage.StorageWireSafety.roundtrip(key.item(),registry);var b=new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(256,8192),registry);try{net.neoforged.neoforge.fluids.FluidStack.STREAM_CODEC.encode(b,key.fluid());var in=new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.wrappedBuffer(copy(b)),registry);try{return key.equals(MeKey.of(net.neoforged.neoforge.fluids.FluidStack.STREAM_CODEC.decode(in)))&&!in.isReadable();}finally{in.release();}}catch(RuntimeException e){return false;}finally{b.release();}}
    private static byte[] copy(RegistryFriendlyByteBuf b){byte[] bytes=new byte[b.readableBytes()];b.getBytes(b.readerIndex(),bytes);return bytes;}
    private static CompoundTag view(MeDeviceMenu m,int slot){var d=m.device.data();var t=new CompoundTag();if(d==null)return t;var ghost=d.ghosts[slot];if(ghost!=null&&safe(ghost,m.device.getLevel().registryAccess()))t.put("ghost",ghost.save(m.device.getLevel().registryAccess()));t.putLong("target",d.targets[slot]);int actual=m.kind.fluid()?slot+MeBuffer.TYPES:slot;var stored=actual<MeBuffer.SIZE?d.main.key(actual):null;t.putLong("stored",actual<MeBuffer.SIZE?d.main.amount(actual):0);if(stored!=null){var name=stored.name().getString();t.putString("stored_name",name.substring(0,Math.min(128,name.length())));if(safe(stored,m.device.getLevel().registryAccess()))t.put("stored_key",stored.save(m.device.getLevel().registryAccess()));}long pending=0;if(m.kind==MeHatches.Kind.PATTERN&&slot<18)for(var e:d.inputs[slot].entries())pending+=e.amount();t.putLong("pending",pending);return t;}
    private static final class Viewer {final UUID session;final CompoundTag[] last=new CompoundTag[MeBuffer.TYPES];int cursor;Viewer(UUID session){this.session=session;}}
    private static final Map<ServerPlayer,Viewer> VIEWERS=new WeakHashMap<>();
    public static void tick(ServerTickEvent.Post event){int budget=98304;for(var player:event.getServer().getPlayerList().getPlayers()){if(!(player.containerMenu instanceof MeDeviceMenu m)||!m.stillValid(player)||m.device.data()==null){VIEWERS.remove(player);continue;}if(event.getServer().getTickCount()%2!=0)continue;var state=VIEWERS.computeIfAbsent(player,p->new Viewer(m.session));if(!state.session.equals(m.session)){state=new Viewer(m.session);VIEWERS.put(player,state);}int count=m.kind==MeHatches.Kind.PATTERN?18:MeBuffer.TYPES;for(int step=0;step<count;step++){int slot=state.cursor++%count;var tag=view(m,slot);boolean heartbeat=event.getServer().getTickCount()%20==0;if(tag.equals(state.last[slot])&&!heartbeat)continue;var packet=new Sync(m.containerId,m.session,slot,tag,m.device.network().active(),m.device.absorb(),m.device.fixedOutputs());int bytes=wireSize(player,packet);if(bytes<0){tag.remove("ghost");tag.remove("stored_key");packet=new Sync(m.containerId,m.session,slot,tag,m.device.network().active(),m.device.absorb(),m.device.fixedOutputs());bytes=wireSize(player,packet);}if(bytes<0||bytes>budget)break;budget-=bytes;state.last[slot]=tag;PacketDistributor.sendToPlayer(player,packet);break;}}}
    public static boolean withdrawFluidBucket(ServerPlayer player,MeDeviceEntity device,int slot) {
        if(slot<0||slot>=MeBuffer.TYPES||device==null||device.data()==null)return false;
        var data=device.data();
        int index=slot+MeBuffer.TYPES;
        var key=data.main.key(index);
        if(key==null||!key.isFluid()||data.main.amount(index)<1000)return false;
        var bucket=net.neoforged.neoforge.fluids.FluidUtil.getFilledBucket(key.fluid().copyWithAmount(1000));
        if(bucket.isEmpty())return false;
        var inventory=player.getInventory();
        int freeSlot=inventory.getFreeSlot();
        if(freeSlot<0)return false;
        // A converted hatch may be above its input limit, so reinserting a failed withdrawal is unsafe.
        var expected=bucket.copy();
        inventory.setItem(freeSlot,bucket);
        var placed=inventory.getItem(freeSlot);
        if(!net.minecraft.world.item.ItemStack.matches(placed,expected)){
            if(net.minecraft.world.item.ItemStack.isSameItemSameComponents(placed,expected))
                inventory.setItem(freeSlot,net.minecraft.world.item.ItemStack.EMPTY);
            return false;
        }
        data.main.extract(index,1000,false);
        device.changed();
        return true;
    }
    private static int wireSize(ServerPlayer player,Sync packet){var b=new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(256,24000),player.registryAccess());try{Sync.CODEC.encode(b,packet);return b.readableBytes()+128;}catch(RuntimeException e){return -1;}finally{b.release();}}
    private MeDevicePackets(){}
}
