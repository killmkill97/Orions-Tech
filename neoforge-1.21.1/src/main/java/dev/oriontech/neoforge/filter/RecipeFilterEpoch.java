package dev.oriontech.neoforge.filter;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
@EventBusSubscriber(modid="orionstech")
public final class RecipeFilterEpoch {
    public static int generation;
    public static int datapackGeneration;
    @SubscribeEvent public static void reload(OnDatapackSyncEvent event){
        generation++;
        // A joining player's initial sync does not replace the server's recipes or tags.
        if(event.getPlayer()==null) datapackGeneration++;
    }
}
