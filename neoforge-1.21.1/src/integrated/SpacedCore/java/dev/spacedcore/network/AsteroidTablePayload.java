package dev.spacedcore.network;

import dev.spacedcore.space.AsteroidConfig;
import java.util.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Public mining rules, independent from undiscovered deposits and their coordinates. */
public record AsteroidTablePayload(UUID snapshot, int page, int pages, List<AsteroidConfig.Type> types) implements CustomPacketPayload {
    private static final Type<AsteroidTablePayload> TYPE = new Type<>(ResourceLocation.parse("orionstech:asteroid_rules"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AsteroidTablePayload> CODEC = StreamCodec.of((b,p) -> {
        b.writeUUID(p.snapshot); b.writeVarInt(p.page); b.writeVarInt(p.pages); b.writeVarInt(p.types.size());
        for (var type : p.types) {
            b.writeUtf(type.id(),32); b.writeVarInt(type.weight()); b.writeVarInt(type.drops().size());
            for (var drop : type.drops()) { b.writeUtf(drop.item(),256); b.writeDouble(drop.chance()); b.writeVarInt(drop.count()); }
        }
    }, b -> {
        UUID snapshot = b.readUUID(); int page = b.readVarInt(), pages = b.readVarInt(), size = b.readVarInt();
        if (pages < 1 || pages > 4096 || page < 0 || page >= pages || size < 0 || size > 64) throw new IllegalArgumentException("Invalid asteroid table page");
        var types = new ArrayList<AsteroidConfig.Type>();
        for (int i=0;i<size;i++) {
            String id = b.readUtf(32); int weight = b.readVarInt(), count = b.readVarInt();
            if (weight < 0 || count < 1 || count > 16) throw new IllegalArgumentException("Invalid asteroid type");
            var drops = new ArrayList<AsteroidConfig.Drop>();
            for (int j=0;j<count;j++) {
                String item = b.readUtf(256); double chance = b.readDouble(); int amount = b.readVarInt();
                if (!Double.isFinite(chance) || chance < 0 || chance > 100 || amount < 1 || amount > 64)
                    throw new IllegalArgumentException("Invalid asteroid drop");
                drops.add(new AsteroidConfig.Drop(item,chance,amount));
            }
            types.add(new AsteroidConfig.Type(id,weight,List.copyOf(drops)));
        }
        return new AsteroidTablePayload(snapshot,page,pages,List.copyOf(types));
    });
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static void register(PayloadRegistrar r) {
        r.playToClient(TYPE,CODEC,(p,c) -> c.enqueueWork(() -> dev.spacedcore.client.AsteroidViewerData.receive(p)));
    }
    public static void send(ServerPlayer player) {
        var types = AsteroidConfig.configuredTypes(); var snapshot = UUID.randomUUID();
        int pages = Math.max(1,(types.size()+63)/64);
        for(int page=0;page<pages;page++) PacketDistributor.sendToPlayer(player,new AsteroidTablePayload(snapshot,page,pages,
                List.copyOf(types.subList(page*64,Math.min(types.size(),(page+1)*64)))));
    }
}
