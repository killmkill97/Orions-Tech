package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.suspensor.*;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid="orionstech",value=Dist.CLIENT)
public final class SuspensorClient {
    private static int sequence,pending;
    private SuspensorClient(){}
    public static SuspensorSettings settings(){var mc=Minecraft.getInstance();var player=mc==null?null:mc.player;return player==null?SuspensorSettings.DEFAULT:SuspensorSettings.read(player);}
    public static void accept(SuspensorPayload.Sync packet){
        var mc=Minecraft.getInstance();if(mc.player==null)return;
        if(packet.sequence()!=0&&packet.sequence()<pending)return;
        packet.settings().save(mc.player);
        if(packet.open())mc.setScreen(new SuspensorScreen());else if(mc.screen instanceof SuspensorScreen screen)screen.refresh();
    }
    public static void change(SuspensorSettings settings){
        var mc=Minecraft.getInstance();if(mc.player==null||mc.player.isSpectator()||!PersonalSuspensorRuntime.hasDevice(mc.player))return;
        var before=settings();
        settings.save(mc.player);SuspensorMovement.prepare(mc.player,true);pending=++sequence;PacketDistributor.sendToServer(new SuspensorPayload(false,settings,pending));
        if(before.flight()!=settings.flight())toggleMessage("flight",settings.flight());
        if(before.airWalk()!=settings.airWalk())toggleMessage("air_walk",settings.airWalk());
        if(before.wallClimb()!=settings.wallClimb())toggleMessage("wall_climb",settings.wallClimb());
    }
    private static void toggleMessage(String feature,boolean enabled){
        var state=Component.translatable(enabled?"options.on":"options.off").withStyle(enabled?net.minecraft.ChatFormatting.GREEN:net.minecraft.ChatFormatting.RED);
        Minecraft.getInstance().player.displayClientMessage(Component.translatable("screen.orionstech.suspensor.toggle",Component.translatable("screen.orionstech.suspensor."+feature),state),true);
    }
    public static void speed(int direction){var next=settings().speedBy(direction);if(next.equals(settings()))return;change(next);var player=Minecraft.getInstance().player;if(player!=null)player.displayClientMessage(Component.translatable("screen.orionstech.suspensor.speed_value",next.speed()),true);}
    public static Component stepName(int step){return step==0?Component.translatable("screen.orionstech.suspensor.step_default"):Component.translatable("screen.orionstech.suspensor.step_blocks",step);}
    public static void step(int direction){var next=settings().stepBy(direction);if(next.equals(settings()))return;change(next);var player=Minecraft.getInstance().player;if(player!=null)player.displayClientMessage(Component.translatable("screen.orionstech.suspensor.step_value",stepName(next.step())),true);}
    public static void toggle(SuspensorKeys.Action action){var s=settings();switch(action){
        case FLIGHT -> change(new SuspensorSettings(!s.flight(),s.airWalk(),s.wallClimb(),s.speed(),s.step()));
        case AIR_WALK -> change(new SuspensorSettings(s.flight(),!s.airWalk(),s.wallClimb(),s.speed(),s.step()));
        case WALL_CLIMB -> change(new SuspensorSettings(s.flight(),s.airWalk(),!s.wallClimb(),s.speed(),s.step()));
        case GUI -> PacketDistributor.sendToServer(new SuspensorPayload(true,s,++sequence));
        default -> {}
    }}
    private static boolean ready(){var mc=Minecraft.getInstance();return mc.screen==null&&mc.player!=null&&!mc.player.isSpectator()&&mc.level!=null&&PersonalSuspensorRuntime.hasDevice(mc.player);}
    private static SuspensorKeys.Action adjustment(){long window=Minecraft.getInstance().getWindow().getWindow();if(SuspensorKeys.down(SuspensorKeys.Action.STEP,window))return SuspensorKeys.Action.STEP;return SuspensorKeys.down(SuspensorKeys.Action.SPEED,window)?SuspensorKeys.Action.SPEED:null;}
    private static void adjust(SuspensorKeys.Action action,int direction){if(action==SuspensorKeys.Action.STEP)step(direction);else speed(direction);}
    @SubscribeEvent public static void key(InputEvent.Key event){
        if(!ready())return;int action=event.getAction();var adjustment=adjustment();
        if((action==GLFW.GLFW_PRESS||action==GLFW.GLFW_REPEAT)&&adjustment!=null&&(event.getKey()==GLFW.GLFW_KEY_UP||event.getKey()==GLFW.GLFW_KEY_DOWN)){
            adjust(adjustment,event.getKey()==GLFW.GLFW_KEY_UP?1:-1);return;
        }
        if(action!=GLFW.GLFW_PRESS)return;for(var binding:SuspensorKeys.Action.values())if(binding!=SuspensorKeys.Action.SPEED&&binding!=SuspensorKeys.Action.STEP&&SuspensorKeys.get(binding)==event.getKey())toggle(binding);
    }
    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Pre event){
        if(!ready()||event.getAction()!=GLFW.GLFW_PRESS)return;
        if(SuspensorKeys.get(SuspensorKeys.Action.SPEED)==-100-event.getButton()||SuspensorKeys.get(SuspensorKeys.Action.STEP)==-100-event.getButton()){event.setCanceled(true);return;}
        for(var binding:SuspensorKeys.Action.values())if(binding!=SuspensorKeys.Action.SPEED&&binding!=SuspensorKeys.Action.STEP&&SuspensorKeys.get(binding)==-100-event.getButton()){toggle(binding);event.setCanceled(true);return;}
    }
    @SubscribeEvent public static void scroll(InputEvent.MouseScrollingEvent event){
        if(!ready()||event.getScrollDeltaY()==0)return;var adjustment=adjustment();if(adjustment==null)return;
        event.setCanceled(true);adjust(adjustment,event.getScrollDeltaY()>0?1:-1);
    }
}
