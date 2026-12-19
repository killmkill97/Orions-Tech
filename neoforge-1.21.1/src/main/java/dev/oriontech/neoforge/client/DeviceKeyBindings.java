package dev.oriontech.neoforge.client;

import com.google.gson.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.nio.file.*;
import java.util.EnumMap;
import java.util.function.Function;

/** 장치별 GUI 단축키. -1은 미지정, -100부터 -107은 마우스 버튼이다. */
final class DeviceKeyBindings<A extends Enum<A>> {
    private final EnumMap<A,Integer> keys;
    private final A[] actions;
    private final String file;
    private final Function<A,String> id;
    private boolean loaded;

    DeviceKeyBindings(Class<A> type,String device,Function<A,String> id){
        keys=new EnumMap<>(type);
        actions=type.getEnumConstants();
        file="orionstech-"+device+"-keys.json";
        this.id=id;
    }
    private Path path(){return FMLPaths.CONFIGDIR.get().resolve(file);}
    static boolean valid(int key){return key==-1||(key>=32&&key<=348)||(key<=-100&&key>=-107);}
    void reload(){
        loaded=true;
        keys.clear();
        if(!Files.isRegularFile(path()))return;
        try{
            var json=JsonParser.parseString(Files.readString(path())).getAsJsonObject();
            for(var action:actions){
                var value=json.get(id.apply(action));
                if(value!=null)assign(action,value.getAsInt());
            }
        }catch(IOException|RuntimeException error){
            LoggerFactory.getLogger(DeviceKeyBindings.class).warn("Cannot load "+file,error);
        }
    }
    int get(A action){
        if(!loaded)reload();
        return keys.getOrDefault(action,-1);
    }
    private void assign(A action,int key){
        if(!valid(key))return;
        if(key!=-1)for(var other:actions)if(other!=action&&get(other)==key)keys.remove(other);
        keys.put(action,key);
    }
    void set(A action,int key){
        if(!valid(key))return;
        if(!loaded)reload();
        assign(action,key);
        var json=new JsonObject();
        for(var binding:actions)json.addProperty(id.apply(binding),get(binding));
        try{
            Files.createDirectories(path().getParent());
            Files.writeString(path(),new GsonBuilder().setPrettyPrinting().create().toJson(json));
        }catch(IOException error){
            LoggerFactory.getLogger(DeviceKeyBindings.class).warn("Cannot save "+file,error);
        }
    }
    Component name(A action){
        return keyName(get(action));
    }
    static Component keyName(int key){
        return key==-1?Component.translatable("screen.orionstech.suspensor.unbound")
                :(key<=-100?InputConstants.Type.MOUSE.getOrCreate(-100-key):InputConstants.Type.KEYSYM.getOrCreate(key)).getDisplayName();
    }
}
