package dev.oriontech.neoforge.suspensor;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record SuspensorPayload(boolean request,SuspensorSettings settings,int sequence) implements CustomPacketPayload {
    public static final Type<SuspensorPayload> TYPE=new Type<>(ResourceLocation.parse("orionstech:suspensor_settings"));
    static void write(RegistryFriendlyByteBuf b,SuspensorSettings s){b.writeBoolean(s.flight());b.writeBoolean(s.airWalk());b.writeBoolean(s.wallClimb());b.writeVarInt(s.speed());b.writeVarInt(s.step());}
    static SuspensorSettings read(RegistryFriendlyByteBuf b){return new SuspensorSettings(b.readBoolean(),b.readBoolean(),b.readBoolean(),b.readVarInt(),b.readVarInt());}
    public static final StreamCodec<RegistryFriendlyByteBuf,SuspensorPayload> CODEC=StreamCodec.of((b,p)->{b.writeBoolean(p.request);write(b,p.settings);b.writeVarInt(p.sequence);},b->new SuspensorPayload(b.readBoolean(),read(b),b.readVarInt()));
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    public static void sync(ServerPlayer player,boolean open){PacketDistributor.sendToPlayer(player,new Sync(open,SuspensorSettings.read(player),0));}
    public static void register(RegisterPayloadHandlersEvent event){
        var registrar=event.registrar("1");
        registrar.playToServer(TYPE,CODEC,(p,c)->c.enqueueWork(()->{
            if(!(c.player() instanceof ServerPlayer player)||player.isSpectator()||!PersonalSuspensorRuntime.hasDevice(player)||!player.isAlive())return;
            if(!p.request){p.settings.save(player);SuspensorMovement.prepare(player,true);}
            PacketDistributor.sendToPlayer(player,new Sync(p.request,SuspensorSettings.read(player),p.sequence));
        }));
        registrar.playToClient(Sync.TYPE,Sync.CODEC,(p,c)->c.enqueueWork(()->dev.oriontech.neoforge.client.SuspensorClient.accept(p)));
    }
    public record Sync(boolean open,SuspensorSettings settings,int sequence) implements CustomPacketPayload {
        public static final Type<Sync> TYPE=new Type<>(ResourceLocation.parse("orionstech:suspensor_sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Sync> CODEC=StreamCodec.of((b,p)->{b.writeBoolean(p.open);write(b,p.settings);b.writeVarInt(p.sequence);},b->new Sync(b.readBoolean(),read(b),b.readVarInt()));
        @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
}
