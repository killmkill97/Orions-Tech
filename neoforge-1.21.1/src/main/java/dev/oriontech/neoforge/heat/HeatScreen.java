package dev.oriontech.neoforge.heat;

import dev.oriontech.neoforge.client.MultiblockTerminal;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class HeatScreen extends AbstractContainerScreen<HeatMenu> {
    public HeatScreen(HeatMenu menu, Inventory inventory, Component title) {
        super(menu,inventory,title);
        imageWidth=300;
        imageHeight=194;
    }
    @Override protected void renderBg(GuiGraphics g,float tick,int mx,int my) {
        MultiblockTerminal.panel(g,leftPos,topPos,imageWidth,imageHeight);
    }
    public static String fmt(double number) { return String.format(Locale.ROOT,"%.2f",number); }
    private void line(GuiGraphics g,int row,String key,Object... args) {
        var text=Component.translatable("heat.orionstech."+key,args);
        g.drawString(font,text,16,36+row*16,key.equals("state.2")?0xffff6666:MultiblockTerminal.TEXT,false);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my) {
        MultiblockTerminal.title(g,font,title);
        if (menu.value(0)==1) {
            line(g,0,menu.value(15)==0?"fan."+menu.value(1):"state."+menu.value(15));
            line(g,1,"temperature",fmt(menu.number(6)));
            line(g,2,"removal",fmt(menu.value(3)/1e6),menu.value(2)*100);
            line(g,3,"fan_stats",menu.value(2),fmt(menu.value(2)*2.5));
            line(g,4,"power",menu.value(3)>0?menu.value(5):0,menu.value(5));
            line(g,5,"energy",menu.value(4),menu.value(5)*32);
            line(g,6,"minimum",26);
            return;
        }
        line(g,0,"state."+menu.value(1));
        var liquid=BuiltInRegistries.FLUID.byId((int)menu.value(12));
        line(g,1,"coolant",menu.value(12)==0 || menu.value(1)==2?Component.literal("—"):liquid.getFluidType().getDescription(),
                menu.value(11),100*menu.value(10));
        line(g,2,"pipes",menu.value(9),menu.value(10));
        line(g,3,"properties",fmt(menu.number(13)),fmt(menu.number(14)));
        line(g,4,"temperature",fmt(menu.number(6)));
        line(g,5,"stored",fmt(menu.value(7)/1e6));
        line(g,6,"capacity",fmt(menu.number(8)));
        line(g,7,"machine",menu.value(2)==0?"—":fmt(menu.number(4)));
        line(g,8,"flow",fmt(menu.value(3)/1e6));
    }
}
