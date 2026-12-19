package dev.oriontech.neoforge.voidfluidstorage;

import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.capabilities.*;
import java.lang.reflect.*;
import java.util.*;

/** Optional public MEStorage capability, loaded only when AE2 is installed. No AE2 code or storage format is copied. */
public final class FluidStorageAe2 {
    private FluidStorageAe2(){}
    @SuppressWarnings({"rawtypes","unchecked"})
    public static void register(RegisterCapabilitiesEvent event){
        if(!net.neoforged.fml.ModList.get().isLoaded("ae2"))return;
        try{
            var capability=(BlockCapability)Class.forName("appeng.api.AECapabilities").getField("ME_STORAGE").get(null);
            Class<?> api=Class.forName("appeng.api.storage.MEStorage"),itemKey=Class.forName("appeng.api.stacks.AEFluidKey"),aeKey=Class.forName("appeng.api.stacks.AEKey"),counter=Class.forName("appeng.api.stacks.KeyCounter");
            Method of=itemKey.getMethod("of",FluidStack.class),toStack=itemKey.getMethod("toStack",int.class),add=counter.getMethod("add",aeKey,long.class);
            event.registerBlockEntity(capability,VoidFluidStorage.ENTITY.get(),(be,side)->{
                VoidFluidStorage.Entity block=(VoidFluidStorage.Entity)be;
                long[] known=new long[360];Arrays.fill(known,-1);Object[] cache=new Object[360];
                return Proxy.newProxyInstance(api.getClassLoader(),new Class[]{api},(proxy,method,args)->{
                    String name=method.getName();
                    if(name.equals("toString"))return "OT Void Bubble Fluid MEStorage";
                    if(name.equals("hashCode"))return System.identityHashCode(proxy);
                    if(name.equals("equals"))return proxy==args[0];
                    if(name.equals("getDescription"))return Component.translatable("block.orionstech.void_bubble_fluid_storage");
                    var inv=block.inventory();
                    if(name.equals("getAvailableStacks")){
                        Object out=args==null||args.length==0?counter.getConstructor().newInstance():args[0];
                        if(inv!=null)synchronized(inv){for(int i=0;i<360;i++){
                            if(known[i]!=inv.keyVersion(i)){
                                var key=inv.key(i);known[i]=inv.keyVersion(i);
                                cache[i]=!key.isEmpty()&&FluidStorageWireSafety.roundtrip(key,block.getLevel().registryAccess())?of.invoke(null,key):null;
                            }
                            if(cache[i]!=null&&inv.count(i)>0)add.invoke(out,cache[i],(long)inv.count(i));
                        }}
                        return method.getReturnType()==void.class?null:out;
                    }
                    if(name.equals("insert")||name.equals("extract")){
                        if(inv==null||!itemKey.isInstance(args[0]))return 0L;
                        var key=(FluidStack)toStack.invoke(args[0],1);long amount=(Long)args[1];
                        if(amount<=0||!FluidStorageWireSafety.roundtrip(key,block.getLevel().registryAccess()))return 0L;
                        boolean simulate=!((Enum<?>)args[2]).name().equals("MODULATE");
                        return name.equals("insert")?inv.insertAnywhere(key,amount,simulate):inv.extractMatching(key,amount,simulate);
                    }
                    if(name.equals("isPreferredStorageFor"))return false;
                    if(method.isDefault())return InvocationHandler.invokeDefault(proxy,method,args==null?new Object[0]:args);
                    throw new UnsupportedOperationException(method.toString());
                });
            });
        }catch(ReflectiveOperationException e){throw new IllegalStateException("Unsupported installed AE2 MEStorage API",e);}
    }
}


