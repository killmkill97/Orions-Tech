package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.disassembler.*;
import dev.oriontech.neoforge.disassembler.DisassemblerSettings.Action;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import java.util.Locale;

@EventBusSubscriber(modid="orionstech",value=Dist.CLIENT)
public final class DisassemblerClient {
    static final DeviceKeyBindings<Action> KEYS=new DeviceKeyBindings<>(Action.class,"disassembler",DisassemblerClient::id);
    private static String id(Action action){return action.name().toLowerCase(Locale.ROOT);}
    private DisassemblerClient(){}

    static DisassemblerSettings settings(){
        var mc=Minecraft.getInstance();
        return mc==null||mc.player==null?DisassemblerSettings.DEFAULT:DisassemblerSettings.read(mc.player);
    }
    public static void accept(DisassemblerPayload.Sync packet){
        var mc=Minecraft.getInstance();
        if(mc.player==null)return;
        packet.settings().save(mc.player);
        if(packet.open())mc.setScreen(new DisassemblerScreen());
        else if(mc.screen instanceof DisassemblerScreen screen)screen.refresh();
    }
    static Component label(Action action,boolean enabled){
        var state=Component.translatable(enabled?"options.on":"options.off").withStyle(enabled?ChatFormatting.GREEN:ChatFormatting.RED);
        return Component.translatable("screen.orionstech.suspensor.toggle",
                Component.translatable("screen.orionstech.disassembler."+id(action)),state);
    }
    static boolean toggle(Action action){
        var mc=Minecraft.getInstance();
        if(mc.player==null||mc.player.isSpectator()||!mc.player.isAlive()||!MatterDisassemblerRuntime.hasDevice(mc.player))return false;
        if(action!=Action.GUI){
            var next=settings().toggle(action);
            next.save(mc.player);
            if(mc.screen==null)mc.player.displayClientMessage(label(action,next.enabled(action)),true);
        }
        PacketDistributor.sendToServer(new DisassemblerPayload(action));
        return true;
    }
    private static boolean trigger(int key){
        if(key==-1||Minecraft.getInstance().screen!=null)return false;
        for(var action:Action.values())if(KEYS.get(action)==key)return toggle(action);
        return false;
    }
    @SubscribeEvent public static void key(InputEvent.Key event){
        if(event.getAction()==GLFW.GLFW_PRESS)trigger(event.getKey());
    }
    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Pre event){
        if(event.getAction()==GLFW.GLFW_PRESS&&trigger(-100-event.getButton()))event.setCanceled(true);
    }
}
