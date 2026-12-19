package dev.oriontech.neoforge.voidstorage;

import io.netty.buffer.Unpooled;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;

public final class StorageViewSync {
    private final long[] sent=new long[120],keys=new long[120];
    private int cursor;private long nextSend;
    private static final Map<net.minecraft.server.MinecraftServer,long[]> BUDGETS=new WeakHashMap<>();
    public StorageViewSync(){reset();}
    public void reset(){Arrays.fill(sent,-1);Arrays.fill(keys,-1);cursor=0;}
    public byte[] encode(VoidInventory inventory,int row,net.minecraft.core.RegistryAccess access){
        var out=new RegistryFriendlyByteBuf(Unpooled.buffer(256,StorageWireSafety.PACKET_BYTES),access);
        int entries=0;
        try{
            out.writeInt(0);
            synchronized(inventory){for(int scan=0;scan<120;scan++){
                int relative=(cursor+scan)%120,slot=row*12+relative;long version=inventory.version(slot);
                if(sent[relative]==version)continue;
                long keyVersion=inventory.keyVersion(slot);boolean full=keys[relative]!=keyVersion;
                var entry=new RegistryFriendlyByteBuf(Unpooled.buffer(128,StorageWireSafety.ITEM_BYTES+128),access);
                try{
                    entry.writeVarInt(relative);entry.writeVarLong(version);entry.writeVarLong(keyVersion);entry.writeVarInt(inventory.count(slot));entry.writeBoolean(full);
                    if(full){
                        var key=inventory.key(slot);byte[] encoded=StorageWireSafety.displayBytes(key,access);
                        boolean simple=encoded==null||inventory.quarantined(slot);
                        entry.writeBoolean(simple);
                        if(simple)entry.writeVarInt(inventory.quarantined(slot)?BuiltInRegistries.ITEM.getId(net.minecraft.world.item.Items.BARRIER):BuiltInRegistries.ITEM.getId(key.getItem()));
                        else entry.writeByteArray(encoded);
                    }
                    if(out.writerIndex()+entry.readableBytes()>StorageWireSafety.PACKET_BYTES-128){cursor=relative;break;}
                    out.writeBytes(entry);entries++;sent[relative]=version;keys[relative]=keyVersion;
                }finally{entry.release();}
            }}
            if(entries==0)return null;out.setInt(0,entries);byte[] bytes=new byte[out.readableBytes()];out.readBytes(bytes);return bytes;
        }finally{out.release();}
    }
    public void send(ServerPlayer player,VoidStorageMenu menu,VoidInventory inventory,long epoch,int row,long tick){
        if(inventory==null||tick<nextSend)return;
        var budget=BUDGETS.computeIfAbsent(player.server,s->new long[]{tick,0});if(budget[0]!=tick){budget[0]=tick;budget[1]=0;}
        if(budget[1]+StorageWireSafety.PACKET_BYTES>98304)return;
        byte[] data=encode(inventory,row,player.registryAccess());nextSend=tick+2;
        if(data!=null){budget[1]+=data.length+64;PacketDistributor.sendToPlayer(player,new StoragePackets.Page(menu.containerId,menu.session,epoch,row,data));}
    }
}
