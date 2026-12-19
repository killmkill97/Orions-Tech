package dev.oriontech.neoforge.ebf;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import java.util.*;

/** 서버의 실제 데이터 팩 레시피/코일 요구 조건을 선택 EMI 클라이언트까지 동기화한다. */
public record EbfRecipeSync(List<String> recipes,List<String> meltingRestrictedInputs) implements CustomPacketPayload {
    public static final Type<EbfRecipeSync> TYPE=new Type<>(ResourceLocation.parse("orionstech:ebf_recipes"));
    public static final StreamCodec<RegistryFriendlyByteBuf,EbfRecipeSync> CODEC=StreamCodec.of((buffer,payload)->{
        buffer.writeVarInt(payload.recipes.size());for(var recipe:payload.recipes)buffer.writeUtf(recipe,32767);
        buffer.writeVarInt(payload.meltingRestrictedInputs.size());for(var id:payload.meltingRestrictedInputs)buffer.writeUtf(id,32767);
    },buffer->{int size=buffer.readVarInt();if(size<0||size>4096)throw new IllegalArgumentException("Invalid EBF recipe count");var recipes=new ArrayList<String>();for(int i=0;i<size;i++)recipes.add(buffer.readUtf(32767));int count=buffer.readVarInt();if(count<0||count>65536)throw new IllegalArgumentException("Invalid EBF input count");var inputs=new ArrayList<String>();for(int i=0;i<count;i++)inputs.add(buffer.readUtf(32767));return new EbfRecipeSync(List.copyOf(recipes),List.copyOf(inputs));});
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    public static void register(RegisterPayloadHandlersEvent event){
        event.registrar("2").playToClient(TYPE,CODEC,(payload,context)->context.enqueueWork(()->{
            EbfData.receive(payload.recipes());
            dev.oriontech.neoforge.machine.DustMeltingRules.receive(payload.meltingRestrictedInputs());
            if(net.neoforged.fml.ModList.get().isLoaded("emi"))dev.oriontech.neoforge.compat.emi.EbfEmiRefresh.refresh();
        }));
    }
    public static void sync(OnDatapackSyncEvent event){
        dev.oriontech.neoforge.machine.DustMeltingRules.refreshServer();
        dev.oriontech.neoforge.machine.MetalProcessingRecipes.invalidateFilters();
        var payload=new EbfRecipeSync(EbfData.wireRecipes(),dev.oriontech.neoforge.machine.DustMeltingRules.wire());
        if(event.getPlayer()!=null)PacketDistributor.sendToPlayer(event.getPlayer(),payload);else for(var player:event.getPlayerList().getPlayers())PacketDistributor.sendToPlayer(player,payload);
    }
}
