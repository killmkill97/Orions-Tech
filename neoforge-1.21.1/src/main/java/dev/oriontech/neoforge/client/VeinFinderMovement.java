package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** 베인 파인더에서만 설정된 전후좌우 키를 전달한다. 다른 GUI의 입력 규칙은 유지한다. */
@EventBusSubscriber(modid="orionstech",value=Dist.CLIENT)
public final class VeinFinderMovement {
    private static Options options;
    private static KeyMapping[] bindings=new KeyMapping[0];
    private static boolean controlled;
    private static KeyMapping[] keys(){
        var current=Minecraft.getInstance().options;if(current!=options){options=current;bindings=current==null?new KeyMapping[0]:new KeyMapping[]{current.keyUp,current.keyDown,current.keyLeft,current.keyRight};}return bindings;
    }
    private static boolean down(KeyMapping key,long window){
        var bound=key.getKey();if(bound.getValue()<0)return false;
        if(bound.getType()==InputConstants.Type.KEYSYM)return InputConstants.isKeyDown(window,bound.getValue());
        if(bound.getType()==InputConstants.Type.MOUSE)return org.lwjgl.glfw.GLFW.glfwGetMouseButton(window,bound.getValue())==org.lwjgl.glfw.GLFW.GLFW_PRESS;
        return key.isDown();
    }
    public static void release(){for(var key:keys())key.setDown(false);}
    public static boolean key(int keyCode,int scanCode,boolean pressed){
        boolean matched=false;for(var key:keys())if(key.matches(keyCode,scanCode)){key.setDown(pressed);matched=true;}return matched;
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Pre event){
        var mc=Minecraft.getInstance();boolean focused=mc.isWindowActive();
        if(mc.screen instanceof VeinFinderScreen){for(var key:keys())key.setDown(focused&&down(key,mc.getWindow().getWindow()));controlled=true;}
        else if(controlled){
            // 게임으로 돌아오면 실제 키 상태를 복원하고, 다른 GUI/비활성 창에서는 해제한다.
            for(var key:keys())key.setDown(mc.screen==null&&focused&&down(key,mc.getWindow().getWindow()));controlled=false;
        }
    }
    private VeinFinderMovement(){}
}
