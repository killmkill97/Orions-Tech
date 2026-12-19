package dev.oriontech.neoforge.drill;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import java.util.UUID;

/** 열린 베인 파인더에만 전달하는 서버 지도 갱신. 이전 창의 지연 응답은 적용하지 않는다. */
public record VeinFinderSync(int menu,UUID session,VeinFinderData survey) implements CustomPacketPayload {
    public static final Type<VeinFinderSync> TYPE=new Type<>(ResourceLocation.parse("orionstech:vein_finder_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf,VeinFinderSync> CODEC=StreamCodec.of((b,p)->{b.writeVarInt(p.menu);b.writeUUID(p.session);p.survey.write(b);},b->new VeinFinderSync(b.readVarInt(),b.readUUID(),VeinFinderData.read(b)));
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    public static void register(RegisterPayloadHandlersEvent event){event.registrar("2").playToClient(TYPE,CODEC,(p,c)->c.enqueueWork(()->{
        if(c.player().containerMenu instanceof VeinFinderMenu menu&&menu.containerId==p.menu)menu.receive(p.session,p.survey);
    }));}
}

