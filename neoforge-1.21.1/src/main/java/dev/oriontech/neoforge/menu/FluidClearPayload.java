package dev.oriontech.neoforge.menu;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.WeakHashMap;

public record FluidClearPayload(int menu,int slot,int action,int sequence) implements CustomPacketPayload {
    public static final int ARM=0,CONFIRM=1,CANCEL=2,EXTRACT_TANK=3,TRANSFER_TANK=4;
    public static final Type<FluidClearPayload> TYPE=new Type<>(ResourceLocation.parse("orionstech:fluid_clear"));
    public static final StreamCodec<RegistryFriendlyByteBuf,FluidClearPayload> CODEC=StreamCodec.of((b,p)->{b.writeVarInt(p.menu);b.writeVarInt(p.slot);b.writeVarInt(p.action);b.writeVarInt(p.sequence);},b->new FluidClearPayload(b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt()));
    private static final WeakHashMap<AbstractContainerMenu,FluidClearConfirmation> PENDING=new WeakHashMap<>();
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    public static void register(RegisterPayloadHandlersEvent event){
        var registrar=event.registrar("1");registrar.playToServer(TYPE,CODEC,(p,c)->c.enqueueWork(()->{
            var player=c.player();var menu=player.containerMenu;if(menu.containerId!=p.menu)return;
            if(p.action==CANCEL){PENDING.remove(menu);return;}
            if(player.isSpectator()||(p.action!=ARM&&p.action!=CONFIRM&&p.action!=EXTRACT_TANK&&p.action!=TRANSFER_TANK)||!menu.stillValid(player))return;
            var target=menu instanceof FluidClearTarget.Menu m?m.fluidClearTarget(p.slot):null;
            if(target==null){PENDING.remove(menu);return;}
            if(p.action==EXTRACT_TANK||p.action==TRANSFER_TANK){
                PENDING.remove(menu);
                dev.oriontech.neoforge.tank.FluidTankItemTransfer.transferCarried(menu,player,target.handler(),p.action==EXTRACT_TANK);
                menu.broadcastChanges();return;
            }
            var confirmation=PENDING.computeIfAbsent(menu,m->new FluidClearConfirmation());
            boolean armed=confirmation.request(target,p.slot,p.action==CONFIRM,System.nanoTime());
            if(!armed)PENDING.remove(menu);menu.broadcastChanges();
            PacketDistributor.sendToPlayer((net.minecraft.server.level.ServerPlayer)player,new Ack(p.menu,p.slot,p.sequence,armed,armed?target.fluid().get().copyWithAmount(1):FluidStack.EMPTY));
        }));
        registrar.playToClient(Ack.TYPE,Ack.CODEC,(p,c)->c.enqueueWork(()->dev.oriontech.neoforge.client.FluidClearClient.ack(p)));
    }
    public record Ack(int menu,int slot,int sequence,boolean armed,FluidStack fluid) implements CustomPacketPayload {
        public static final Type<Ack> TYPE=new Type<>(ResourceLocation.parse("orionstech:fluid_clear_ack"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Ack> CODEC=StreamCodec.of((b,p)->{b.writeVarInt(p.menu);b.writeVarInt(p.slot);b.writeVarInt(p.sequence);b.writeBoolean(p.armed);FluidStack.OPTIONAL_STREAM_CODEC.encode(b,p.fluid);},b->new Ack(b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readBoolean(),FluidStack.OPTIONAL_STREAM_CODEC.decode(b)));
        @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
}
