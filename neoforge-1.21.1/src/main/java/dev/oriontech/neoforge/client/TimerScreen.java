package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.redstone.TimerBlock.Settings;
import dev.oriontech.neoforge.redstone.TimerMenu;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

public final class TimerScreen extends AbstractContainerScreen<TimerMenu> {
    private EditBox period,pulse;
    private Settings current,sent;
    private Component periodTime,pulseTime;

    public TimerScreen(TimerMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        imageWidth=224;
        imageHeight=153;
        sent=current=menu.initial;
    }

    private static Component tr(String name) {
        return Component.translatable("screen.orionstech.timer."+name);
    }

    @Override protected void init() {
        super.init();
        period=field(40,"period",sent.period());
        pulse=field(81,"pulse",sent.pulse());
        update();
    }

    private EditBox field(int y,String name,int initial) {
        var field=addRenderableWidget(new EditBox(font,leftPos+31,topPos+y,80,16,tr(name)));
        field.setMaxLength(10);
        field.setFilter(s->s.matches("[0-9]{0,10}") && (s.isEmpty() || Long.parseLong(s)<=Integer.MAX_VALUE));
        field.setValue(Integer.toString(initial));
        field.setResponder(s->update());
        for(int step:new int[]{-1,1}) {
            addRenderableWidget(Button.builder(Component.literal(step<0?"-":"+"),b->{
                int change=step*(hasShiftDown()?20:1);
                int n=Math.clamp((long)value(field)+change,field==period?2:1,Integer.MAX_VALUE);
                field.setValue(Integer.toString(n));
            }).bounds(leftPos+(step<0?10:114),topPos+y-1,18,18).build());
        }
        return field;
    }
    private static int value(EditBox field) {
        return field.getValue().isEmpty()?0:Integer.parseInt(field.getValue());
    }
    private static Component seconds(int ticks) {
        return Component.literal(String.format(Locale.ROOT,"%.2f s",ticks/20.0));
    }
    private void update() {
        current=new Settings(value(period),value(pulse));
        periodTime=seconds(current.period());
        pulseTime=seconds(current.pulse());
        if(current.valid() && !current.equals(sent)) {
            PacketDistributor.sendToServer(new TimerMenu.Edit(menu.containerId,current));
            sent=current;
        }
    }
    @Override public boolean keyPressed(int key,int scan,int mods) {
        if(key!=256 && key!=258 && getFocused() instanceof EditBox box) {
            if(key==257 || key==335)setFocused(null);
            else box.keyPressed(key,scan,mods);
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        ModGuiStyle.panel(g,leftPos,topPos,imageWidth,imageHeight);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my) {
        MultiblockTerminal.title(g,font,title);
        g.drawString(font,tr("units"),imageWidth-10-font.width(tr("units")),10,0xFF555555,false);
        g.drawString(font,tr("period"),10,27,0xFF303030,false);
        g.drawString(font,tr("pulse"),10,68,0xFF303030,false);
        g.drawString(font,periodTime,140,44,0xFF383838,false);
        g.drawString(font,pulseTime,140,85,0xFF383838,false);
        g.fill(10,108,214,126,0xFF232323);
        if(current.valid()) {
            int width=Math.clamp(98L*current.pulse()/current.period(),1,97);
            for(int x:new int[]{14,114}) {
                g.fill(x,112,x+width,122,0xFFEB5040);
                g.fill(x+width,120,x+98,122,0xFF8F4337);
            }
        }
        g.drawString(font,tr(current.valid()?"step":"invalid"),10,133,current.valid()?0xFF444444:0xFF9B1818,false);
    }
}
