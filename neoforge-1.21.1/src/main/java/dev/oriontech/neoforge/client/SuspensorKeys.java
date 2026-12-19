package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.network.chat.Component;
/** 조작 설정의 KeyMapping과 독립적인 GUI 지정 단축키. -1=미지정, -100 이하=마우스. */
public final class SuspensorKeys {
    public enum Action {FLIGHT("flight"),AIR_WALK("air_walk"),WALL_CLIMB("wall_climb"),SPEED("speed"),STEP("step"),GUI("gui");
        public final String id;Action(String id){this.id=id;}}
    static final DeviceKeyBindings<Action> KEYS=new DeviceKeyBindings<>(Action.class,"suspensor",action->action.id);
    private SuspensorKeys(){}
    static boolean valid(int key){return DeviceKeyBindings.valid(key);}
    public static int get(Action action){return KEYS.get(action);}
    public static void set(Action action,int key){KEYS.set(action,key);}
    public static Component name(Action action){return KEYS.name(action);}
    public static boolean down(Action action,long window){int key=get(action);if(key==-1)return false;return key<=-100?org.lwjgl.glfw.GLFW.glfwGetMouseButton(window,-100-key)==1:InputConstants.isKeyDown(window,key);}
}
