package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.disassembler.DisassemblerSettings.Action;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import java.util.EnumMap;

final class DisassemblerScreen extends Screen {
    private static final int HEIGHT=206;
    private final EnumMap<Action,Button> bindings=new EnumMap<>(Action.class),toggles=new EnumMap<>(Action.class);
    private Action capturing;
    private int left,top,panelWidth;

    DisassemblerScreen(){super(Component.translatable("item.orionstech.personal_matter_disassembler"));}
    @Override protected void init(){
        panelWidth=Math.min(344,width-12);
        left=(width-panelWidth)/2;
        top=(height-HEIGHT)/2;
        int half=(panelWidth-28)/2;
        int y=top+32;
        for(var action:Action.values()){
            if(action!=Action.GUI)toggles.put(action,addRenderableWidget(Button.builder(Component.empty(),b->{
                DisassemblerClient.toggle(action);
                refresh();
            }).bounds(left+10,y,half,20).build()));
            bindings.put(action,addRenderableWidget(Button.builder(Component.empty(),b->{
                capturing=action;
                refresh();
            }).bounds(left+18+half,y,half,20).build()));
            y+=24;
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"),b->onClose())
                .bounds(left+panelWidth/2-45,top+178,90,20).build());
        refresh();
    }
    void refresh(){
        var settings=DisassemblerClient.settings();
        toggles.forEach((action,button)->button.setMessage(DisassemblerClient.label(action,settings.enabled(action))));
        bindings.forEach((action,button)->button.setMessage(capturing==action
                ?Component.translatable("screen.orionstech.suspensor.press_key")
                :Component.translatable("screen.orionstech.suspensor.bind",DisassemblerClient.KEYS.name(action))));
    }
    private boolean bind(int key){
        DisassemblerClient.KEYS.set(capturing,key);
        capturing=null;
        refresh();
        return true;
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers){
        if(capturing!=null)return bind(key==GLFW.GLFW_KEY_ESCAPE||key==GLFW.GLFW_KEY_DELETE||key==GLFW.GLFW_KEY_BACKSPACE?-1:key);
        return super.keyPressed(key,scan,modifiers);
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        return capturing!=null?bind(-100-button):super.mouseClicked(x,y,button);
    }
    @Override public void renderBackground(GuiGraphics g,int mouseX,int mouseY,float partial){
        super.renderBackground(g,mouseX,mouseY,partial);
        ModGuiStyle.panel(g,left,top,panelWidth,HEIGHT);
        g.drawCenteredString(font,title,left+panelWidth/2,top+12,0xFFFFFFFF);
        g.drawString(font,Component.translatable("screen.orionstech.suspensor.gui"),left+12,top+134,0xFF404040,false);
        g.drawString(font,Component.translatable("screen.orionstech.disassembler.hint"),left+10,top+154,0xFF404040,false);
        g.drawString(font,Component.translatable("screen.orionstech.suspensor.clear_hint"),left+10,top+166,0xFF404040,false);
    }
    @Override public boolean isPauseScreen(){return false;}
}
