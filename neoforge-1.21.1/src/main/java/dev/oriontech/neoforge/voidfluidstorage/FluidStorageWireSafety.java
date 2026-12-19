package dev.oriontech.neoforge.voidfluidstorage;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.fluids.FluidStack;
import dev.oriontech.neoforge.voidstorage.StorageWireSafety;

/** Keep original components on the server; only bounded, lossless keys enter GUI/AE2 packets. */
public final class FluidStorageWireSafety {
    private FluidStorageWireSafety(){}
    public static byte[] displayBytes(FluidStack key,RegistryAccess access){
        var out=new RegistryFriendlyByteBuf(Unpooled.buffer(128,StorageWireSafety.ITEM_BYTES),access);
        try{
            FluidStack.OPTIONAL_STREAM_CODEC.encode(out,key);
            byte[] data=new byte[out.readableBytes()];out.readBytes(data);
            var in=new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(data),access);
            try{return FluidStack.matches(key,FluidStack.OPTIONAL_STREAM_CODEC.decode(in))&&!in.isReadable()?data:null;}
            finally{in.release();}
        }catch(RuntimeException e){return null;}finally{out.release();}
    }
    public static boolean roundtrip(FluidStack key,RegistryAccess access){return displayBytes(key,access)!=null;}
}
