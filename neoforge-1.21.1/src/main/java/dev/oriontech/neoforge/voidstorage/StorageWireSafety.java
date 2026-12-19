package dev.oriontech.neoforge.voidstorage;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;

public final class StorageWireSafety {
    public static final int ITEM_BYTES=8192,PACKET_BYTES=24576,INVENTORY_BYTES=262144;
    private StorageWireSafety(){}
    public static byte[] encode(ItemStack stack,RegistryAccess access){
        var b=new RegistryFriendlyByteBuf(Unpooled.buffer(256,ITEM_BYTES),access);
        try{ItemStack.OPTIONAL_STREAM_CODEC.encode(b,stack);byte[] data=new byte[b.readableBytes()];b.readBytes(data);return data;}
        catch(RuntimeException e){return null;}finally{b.release();}
    }
    public static boolean roundtrip(ItemStack stack,RegistryAccess access){
        byte[] data=encode(stack,access);return data!=null&&sameDecoded(stack,data,access);
    }
    public static byte[] displayBytes(ItemStack stack,RegistryAccess access){byte[] data=encode(stack,access);return data!=null&&sameDecoded(stack,data,access)?data:null;}
    private static boolean sameDecoded(ItemStack stack,byte[] data,RegistryAccess access){
        var b=new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(data),access);
        try{return ItemStack.matches(stack,ItemStack.OPTIONAL_STREAM_CODEC.decode(b))&&!b.isReadable();}
        catch(RuntimeException e){return false;}finally{b.release();}
    }
    /** Forecast the vanilla full inventory packet, including a carried stack and pessimistic extra copies. */
    public static boolean canCarry(ServerPlayer player,ItemStack extra){
        var access=player.registryAccess();if(!extra.isEmpty()&&!roundtrip(extra,access))return false;
        long bytes=512;
        for(var slot:player.inventoryMenu.slots){byte[] data=encode(slot.getItem(),access);if(data==null)return false;bytes+=data.length;}
        byte[] carried=encode(player.containerMenu.getCarried(),access);if(carried==null)return false;bytes+=carried.length;
        byte[] more=encode(extra,access);return more!=null&&bytes+2L*more.length<INVENTORY_BYTES;
    }
}
