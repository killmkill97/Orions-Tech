package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.ebf.EbfMenu;
import static dev.oriontech.neoforge.heat.HeatScreen.fmt;
import dev.oriontech.neoforge.machine.PowerTier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** 공통 회색 패널 안의 검은 터미널. 저장 슬롯/그림은 없다. */
public final class EbfScreen extends VoltageMachineScreen<EbfMenu> {
    private net.minecraft.client.gui.components.Button gasMode;

    @Override protected void init(){
        super.init();
        gasMode=addRenderableWidget(net.minecraft.client.gui.components.Button.builder(gasLabel(),
                b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,EbfMenu.GAS_BUTTON))
                .bounds(leftPos+imageWidth-124,topPos+4,118,18).build());
    }
    private Component gasLabel(){return Component.translatable(menu.value(12)==1?"screen.orionstech.ebf.gas_on":"screen.orionstech.ebf.gas_off");}
    @Override protected void containerTick(){super.containerTick();gasMode.setMessage(gasLabel());gasMode.active=menu.value(2)==0;}
    private static final int TEXT=MultiblockTerminal.TEXT;
    public EbfScreen(EbfMenu menu,Inventory inventory,Component title){super(menu,inventory,title);imageWidth=menu.isTmc()?332:300;imageHeight=menu.isTmc()?220:148;}
    @Override protected int headerReservedWidth() { return 128; }
    @Override protected int tier(){return Math.clamp(menu.value(3),0,PowerTier.values().length-1);}
    @Override protected int maximum(){return Math.clamp(menu.value(4),0,PowerTier.values().length-1);}
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        MultiblockTerminal.panel(g, leftPos, topPos, imageWidth, imageHeight);
        if (menu.isTmc() && menu.value(0) == 0) return;
        MultiblockTerminal.progress(g, leftPos + 16, topPos + imageHeight - 28, imageWidth - 32, menu.value(1), menu.value(2));
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        MultiblockTerminal.title(g, font, title);
        MultiblockTerminal.formation(g, font, menu.value(0) > 0);
        if (menu.isTmc() && menu.value(0) == 0) {
            if (menu.value(5)==9) g.drawString(font, Component.translatable("screen.orionstech.ebf.status.9"),16,52,0xffff6666,false);
            return;
        }
        int y=52;
        if (menu.isTmc()) {
            g.drawString(font, Component.translatable("screen.orionstech.large_furnace.parallel",menu.value(14),menu.value(13)),16,y,TEXT,false);
            y+=16;
            g.drawString(font, Component.translatable("screen.orionstech.tmc.pressure", menu.pressure(),
                    menu.pressureRange(), menu.pressureRate()).append(menu.costs().pressureMark()), 16, y, TEXT, false);
            y+=15;
            double stored=menu.thermalValue(24)/1e6;
            long capacity=menu.thermalValue(28);
            double temp=26+stored/Math.max(1,capacity);
            g.drawString(font,Component.translatable("heat.orionstech.tmc_temp",fmt(temp),fmt(menu.value(23)/100.0)),
                    16,y,temp>180?0xffff9955:TEXT,false);
            y+=14;
            g.drawString(font,Component.translatable("heat.orionstech.tmc_stored",fmt(stored),capacity),16,y,TEXT,false);
            y+=14;
            g.drawString(font,Component.translatable("heat.orionstech.tmc_flow",fmt(menu.thermalValue(32)/1e6),menu.costs().heatMark(),
                    fmt(menu.thermalValue(36)/1e6)),16,y,TEXT,false);
            y+=14;
        }
        Component recipe=Component.translatable("screen.orionstech.ebf.none");
        if(menu.value(2)>0)recipe=BuiltInRegistries.ITEM.byId(menu.value(6)&0xFFFF).getDescription().copy().append(" -> ").append(BuiltInRegistries.ITEM.byId(menu.value(7)&0xFFFF).getDescription());
        g.drawString(font,Component.translatable("screen.orionstech.ebf.processing").append(recipe),16,y,TEXT,false);y+=16;
        String progressSeconds=MultiblockTerminal.seconds(menu.value(1));
        String durationSeconds=MultiblockTerminal.seconds(menu.value(2));
        g.drawString(font,Component.translatable("screen.orionstech.ebf.progress",progressSeconds,durationSeconds),16,y,TEXT,false);y+=16;
        int status=Math.clamp(menu.value(5),0,9);g.drawString(font,Component.translatable("screen.orionstech.ebf.status."+status),16,y,TEXT,false);y+=16;
        long power=(menu.value(9)&0xFFFFL)|((menu.value(10)&0xFFFFL)<<16);
        g.drawString(font,Component.translatable("screen.orionstech.ebf.profile",menu.value(8),menu.value(11),PowerTier.values()[tier()].label(),power),16,y,TEXT,false);
    }
}



