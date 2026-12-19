package dev.oriontech.neoforge.filter;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import java.util.*;
@EventBusSubscriber(modid="orionstech")
public final class FilterSync {
    private record Seen(int id,CompoundTag data){}
    private static final Map<ServerPlayer,Seen> LAST=new WeakHashMap<>();
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event){
        if(!(event.getEntity() instanceof ServerPlayer player))return;var menu=player.containerMenu;
        if(menu==player.inventoryMenu){LAST.remove(player);return;}
        var data=FilterPackets.snapshot(menu);var old=LAST.get(player);
        if(old==null||old.id()!=menu.containerId||!old.data().equals(data)){LAST.put(player,new Seen(menu.containerId,data));FilterPackets.sync(player,menu);}
    }
}
