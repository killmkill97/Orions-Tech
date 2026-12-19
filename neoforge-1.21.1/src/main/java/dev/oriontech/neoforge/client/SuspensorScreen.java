package dev.oriontech.neoforge.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.*;
import org.lwjgl.glfw.GLFW;

public final class SuspensorScreen extends Screen {
    private final EnumMap<SuspensorKeys.Action,Button> bindings=new EnumMap<>(SuspensorKeys.Action.class),toggles=new EnumMap<>(SuspensorKeys.Action.class);
    private SuspensorKeys.Action capturing;
    private int left,top,panelWidth;
    public SuspensorScreen(){super(Component.translatable("item.orionstech.personal_suspensor"));}
    @Override protected void init(){
        panelWidth=Math.min(344,width-12);left=(width-panelWidth)/2;top=(height-230)/2;bindings.clear();toggles.clear();int half=(panelWidth-28)/2;
        var actions=SuspensorKeys.Action.values();
        for(int i=0;i<actions.length;i++){
            var action=actions[i];int y=top+32+i*24;
            if(i<3)toggles.put(action,addRenderableWidget(Button.builder(Component.empty(),b->{SuspensorClient.toggle(action);refresh();}).bounds(left+10,y,half,20).build()));
            else if(action==SuspensorKeys.Action.SPEED||action==SuspensorKeys.Action.STEP){
                addRenderableWidget(Button.builder(Component.literal("−"),b->{if(action==SuspensorKeys.Action.STEP)SuspensorClient.step(-1);else SuspensorClient.speed(-1);refresh();}).bounds(left+10,y,22,20).build());
                addRenderableWidget(Button.builder(Component.literal("+"),b->{if(action==SuspensorKeys.Action.STEP)SuspensorClient.step(1);else SuspensorClient.speed(1);refresh();}).bounds(left+half-12,y,22,20).build());
            }
            bindings.put(action,addRenderableWidget(Button.builder(Component.empty(),b->{capturing=action;refresh();}).bounds(left+18+half,y,half,20).build()));
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"),b->onClose()).bounds(left+panelWidth/2-45,top+202,90,20).build());refresh();
    }
    public void refresh(){
        var s=SuspensorClient.settings();
        for(var entry:toggles.entrySet()){boolean enabled=switch(entry.getKey()){case FLIGHT->s.flight();case AIR_WALK->s.airWalk();case WALL_CLIMB->s.wallClimb();default->false;};entry.getValue().setMessage(Component.translatable("screen.orionstech.suspensor.toggle",Component.translatable("screen.orionstech.suspensor."+entry.getKey().id),Component.translatable(enabled?"options.on":"options.off")));}
        for(var entry:bindings.entrySet())entry.getValue().setMessage(capturing==entry.getKey()?Component.translatable("screen.orionstech.suspensor.press_key"):Component.translatable("screen.orionstech.suspensor.bind",SuspensorKeys.name(entry.getKey())));
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers){
        if(capturing!=null){SuspensorKeys.set(capturing,key==GLFW.GLFW_KEY_ESCAPE||key==GLFW.GLFW_KEY_DELETE||key==GLFW.GLFW_KEY_BACKSPACE?-1:key);capturing=null;refresh();return true;}
        return super.keyPressed(key,scan,modifiers);
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        if(capturing!=null){SuspensorKeys.set(capturing,-100-button);capturing=null;refresh();return true;}return super.mouseClicked(x,y,button);
    }
    @Override public void renderBackground(GuiGraphics g,int mouseX,int mouseY,float partial){
        // Screen.render가 배경 처리 후 버튼을 그린다. 흐림 효과보다 패널/글자가 먼저 그려지지 않게 한다.
        super.renderBackground(g,mouseX,mouseY,partial);
        ModGuiStyle.panel(g,left,top,panelWidth,230);g.drawCenteredString(font,title,left+panelWidth/2,top+12,0xFFFFFFFF);
        int half=(panelWidth-28)/2;
        g.drawCenteredString(font,Component.translatable("screen.orionstech.suspensor.speed_value",SuspensorClient.settings().speed()),left+10+half/2,top+110,0xFF404040);
        g.drawCenteredString(font,Component.translatable("screen.orionstech.suspensor.step_value",SuspensorClient.stepName(SuspensorClient.settings().step())),left+10+half/2,top+134,0xFF404040);
        g.drawString(font,Component.translatable("screen.orionstech.suspensor.gui"),left+12,top+158,0xFF404040,false);
        g.drawString(font,Component.translatable("screen.orionstech.suspensor.hint"),left+10,top+178,0xFF404040,false);
        g.drawString(font,Component.translatable("screen.orionstech.suspensor.clear_hint"),left+10,top+190,0xFF404040,false);
    }
    @Override public boolean isPauseScreen(){return false;}
}
