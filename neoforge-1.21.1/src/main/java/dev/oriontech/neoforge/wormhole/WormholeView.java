package dev.oriontech.neoforge.wormhole;

import net.minecraft.core.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import java.util.*;
import java.util.function.Consumer;

/** 가까운 관찰자가 요청한 상대편 지형만 전송한다. 서버 월드/원격 클라이언트 월드를 상시 생성하지 않는다. */
public final class WormholeView {
    public static final int RADIUS=8,SIDE=RADIUS*2+1,VOLUME=SIDE*SIDE*SIDE;
    public record Scene(BlockPos center,UUID pair,WormholeData.End peer,int sky,int grass,int foliage,int water,int[] blocks,byte[] lights) implements CustomPacketPayload {
        public static final Type<Scene> TYPE=new Type<>(ResourceLocation.parse("orionstech:wormhole_scene"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Scene> CODEC=StreamCodec.of((b,p)->{
            b.writeBlockPos(p.center);b.writeUUID(p.pair);b.writeNbt(p.peer==null?new net.minecraft.nbt.CompoundTag():WormholeData.encode(p.peer));b.writeInt(p.sky);b.writeInt(p.grass);b.writeInt(p.foliage);b.writeInt(p.water);
            // 고정 부피 + 팔레트로 빈 공간과 반복 블록의 패킷 비용을 제한한다.
            var palette=new LinkedHashMap<Integer,Integer>();for(int state:p.blocks)palette.computeIfAbsent(state,k->palette.size());b.writeVarInt(palette.size());for(int state:palette.keySet())b.writeVarInt(state);
            if(p.blocks.length!=VOLUME||p.lights.length!=VOLUME)throw new IllegalArgumentException("Invalid wormhole scene size");
            for(int i=0;i<VOLUME;){int run=1;while(i+run<VOLUME&&p.blocks[i+run]==p.blocks[i]&&p.lights[i+run]==p.lights[i])run++;b.writeVarInt(run);b.writeVarInt(palette.get(p.blocks[i]));b.writeByte(p.lights[i]);i+=run;}
        },b->{var center=b.readBlockPos();var pair=b.readUUID();var tag=b.readNbt();var peer=tag==null?null:WormholeData.decode(tag);int sky=b.readInt(),grass=b.readInt(),foliage=b.readInt(),water=b.readInt();
            int count=b.readVarInt();if(count<1||count>VOLUME)throw new IllegalArgumentException("Invalid wormhole scene palette");var palette=new int[count];for(int i=0;i<count;i++)palette[i]=b.readVarInt();var states=new int[VOLUME];var lights=new byte[VOLUME];for(int i=0;i<VOLUME;){int run=b.readVarInt(),index=b.readVarInt();byte light=b.readByte();if(run<1||run>VOLUME-i||index<0||index>=count)throw new IllegalArgumentException("Invalid wormhole scene run");Arrays.fill(states,i,i+run,palette[index]);Arrays.fill(lights,i,i+run,light);i+=run;}return new Scene(center,pair,peer,sky,grass,foliage,water,states,lights);});
        @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Request(BlockPos center,UUID pair) implements CustomPacketPayload {
        public static final Type<Request> TYPE=new Type<>(ResourceLocation.parse("orionstech:wormhole_view"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,p)->{b.writeBlockPos(p.center);b.writeUUID(p.pair);},b->new Request(b.readBlockPos(),b.readUUID()));
        @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public static Consumer<Scene> client=scene->{};
    private static final Map<ServerPlayer,Long> LAST=new WeakHashMap<>();
    private record Cached(long tick,Scene scene){}
    private static final Map<ServerLevel,Map<WormholeData.Address,Cached>> CACHE=new WeakHashMap<>();
    public static void register(RegisterPayloadHandlersEvent event){
        var registrar=event.registrar("1");registrar.playToServer(Request.TYPE,Request.CODEC,(p,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer player)request(player,p);}));
        registrar.playToClient(Scene.TYPE,Scene.CODEC,(p,c)->c.enqueueWork(()->client.accept(p)));
    }
    private static void request(ServerPlayer player,Request request){
        var source=player.serverLevel();long now=source.getGameTime();if(now-LAST.getOrDefault(player,Long.MIN_VALUE/2)<20||player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(request.center))>24*24||!source.hasChunkAt(request.center))return;LAST.put(player,now);
        var data=WormholeData.get(source);var end=data.at(new WormholeData.Address(source.dimension().location(),request.center));if(end==null||!end.pair().equals(request.pair)||!WormholeLinks.loaded(source,end))return;var peer=data.peer(end);if(peer==null)return;
        var target=source.getServer().getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,peer.address().dimension()));if(target==null)return;var center=peer.address().center();
        target.getChunkSource().addRegionTicket(TicketType.PORTAL,new ChunkPos(center),2,center);
        // 상시 티켓은 없으며 관찰 요청이 끊기면 바닐라 PORTAL 티켓이 만료된다.
        for(int x=(center.getX()-RADIUS)>>4;x<=(center.getX()+RADIUS)>>4;x++)for(int z=(center.getZ()-RADIUS)>>4;z<=(center.getZ()+RADIUS)>>4;z++)target.getChunk(x,z);
        if(!WormholeLinks.loaded(target,peer))return;
        var cache=CACHE.computeIfAbsent(target,k->new HashMap<>());cache.entrySet().removeIf(e->now-e.getValue().tick>100);var cached=cache.get(peer.address());Scene scene;
        if(cached!=null&&now-cached.tick<20&&peer.equals(cached.scene.peer))scene=cached.scene;
        else{
            int[] blocks=new int[VOLUME];byte[] lights=new byte[VOLUME];var cursor=new BlockPos.MutableBlockPos();
            for(int y=0;y<SIDE;y++)for(int z=0;z<SIDE;z++)for(int x=0;x<SIDE;x++){int i=(y*SIDE+z)*SIDE+x;cursor.set(center.getX()+x-RADIUS,center.getY()+y-RADIUS,center.getZ()+z-RADIUS);var state=target.getBlockState(cursor);blocks[i]=state.getBlock() instanceof WormholeBlock?0:Block.getId(state);lights[i]=(byte)((target.getBrightness(net.minecraft.world.level.LightLayer.SKY,cursor)<<4)|target.getBrightness(net.minecraft.world.level.LightLayer.BLOCK,cursor));}
            var biome=target.getBiome(center).value();scene=new Scene(request.center,end.pair(),peer,biome.getSkyColor(),biome.getGrassColor(center.getX(),center.getZ()),biome.getFoliageColor(),biome.getWaterColor(),blocks,lights);cache.put(peer.address(),new Cached(now,scene));
        }
        PacketDistributor.sendToPlayer(player,new Scene(request.center,end.pair(),peer,scene.sky,scene.grass,scene.foliage,scene.water,scene.blocks,scene.lights));
    }
    private WormholeView(){}
}
