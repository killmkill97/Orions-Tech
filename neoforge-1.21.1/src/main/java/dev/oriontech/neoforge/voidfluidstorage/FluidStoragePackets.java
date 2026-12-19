package dev.oriontech.neoforge.voidfluidstorage;

import io.netty.buffer.Unpooled;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import java.util.UUID;

public final class FluidStoragePackets {
    public record Request(int menu,UUID session,long epoch,int row,int slot,int button,boolean shift,long keyVersion) implements CustomPacketPayload {
        public static final Type<Request> TYPE=new Type<>(ResourceLocation.parse("orionstech:void_fluid_storage_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,p)->{b.writeVarInt(p.menu);b.writeUUID(p.session);b.writeVarLong(p.epoch);b.writeVarInt(p.row);b.writeVarInt(p.slot);b.writeByte(p.button);b.writeBoolean(p.shift);b.writeVarLong(p.keyVersion);},b->new Request(b.readVarInt(),b.readUUID(),b.readVarLong(),b.readVarInt(),b.readVarInt(),b.readByte(),b.readBoolean(),b.readVarLong()));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Page(int menu,UUID session,long epoch,int row,byte[] bytes) implements CustomPacketPayload {
        public static final Type<Page> TYPE=new Type<>(ResourceLocation.parse("orionstech:void_fluid_storage_page"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Page> CODEC=StreamCodec.of((b,p)->{b.writeVarInt(p.menu);b.writeUUID(p.session);b.writeVarLong(p.epoch);b.writeVarInt(p.row);b.writeByteArray(p.bytes);},b->new Page(b.readVarInt(),b.readUUID(),b.readVarLong(),b.readVarInt(),b.readByteArray(dev.oriontech.neoforge.voidstorage.StorageWireSafety.PACKET_BYTES)));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
        public void apply(VoidFluidStorageMenu target,net.minecraft.core.RegistryAccess access){
            apply(target.containerId,target.session,target.view,access);
        }
        public void apply(int expectedMenu,UUID expectedSession,FluidStorageViewClient target,net.minecraft.core.RegistryAccess access){
            if(menu!=expectedMenu||!session.equals(expectedSession)||epoch!=target.epoch||row!=target.row)return;
            var b=new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(bytes),access);
            try{int entries=b.readInt();if(entries<0||entries>120)throw new IllegalArgumentException("Invalid visible slot count");
                for(int i=0;i<entries;i++){
                    int slot=b.readVarInt();long version=b.readVarLong(),keyVersion=b.readVarLong();int count=b.readVarInt();boolean full=b.readBoolean(),simple=false;var icon=FluidStack.EMPTY;
                    if(full){simple=b.readBoolean();if(simple)icon=new FluidStack(BuiltInRegistries.FLUID.byId(b.readVarInt()),1);else{
                        byte[] data=b.readByteArray(dev.oriontech.neoforge.voidstorage.StorageWireSafety.ITEM_BYTES);var itemBuffer=new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(data),access);
                        try{icon=FluidStack.OPTIONAL_STREAM_CODEC.decode(itemBuffer);}finally{itemBuffer.release();}
                    }}
                    target.update(epoch,row,slot,version,keyVersion,count,full,icon,simple);
                }
            }finally{b.release();}
        }
    }
    public static void register(RegisterPayloadHandlersEvent event){var registrar=event.registrar("1");
        registrar.playToServer(Request.TYPE,Request.CODEC,(p,c)->c.enqueueWork(()->{
            if(c.player() instanceof ServerPlayer player&&player.containerMenu instanceof VoidFluidStorageMenu menu&&menu.containerId==p.menu&&menu.session.equals(p.session)){
                if(p.slot==-1)menu.page(player,p.epoch,p.row);else menu.action(player,p.epoch,p.row,p.slot,p.button,p.shift,p.keyVersion);
            }
        }));
        registrar.playToClient(Page.TYPE,Page.CODEC,(p,c)->c.enqueueWork(()->{if(c.player().containerMenu instanceof VoidFluidStorageMenu menu)p.apply(menu,c.player().registryAccess());}));
    }
}


