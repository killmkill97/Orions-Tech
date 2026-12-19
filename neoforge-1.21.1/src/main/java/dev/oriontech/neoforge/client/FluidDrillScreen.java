package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.drill.*;
import dev.oriontech.neoforge.machine.PowerTier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class FluidDrillScreen extends VoltageMachineScreen<FluidDrillMenu> {
    @Override protected int maximum() { return Math.clamp(menu.value(4), 0, PowerTier.values().length - 1); }
    @Override protected int tier() { return Math.clamp(menu.value(3), 0, PowerTier.values().length - 1); }
    @Override protected int minimum() { return FluidDrillRuntime.MIN_TIER; }
    public FluidDrillScreen(FluidDrillMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=324;imageHeight=172;}
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        MultiblockTerminal.panel(g, leftPos, topPos, imageWidth, imageHeight);
        MultiblockTerminal.progress(g, leftPos + 16, topPos + imageHeight - 28, imageWidth - 32, menu.value(1), menu.value(2));
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        MultiblockTerminal.title(g, font, title);int y=36,text=MultiblockTerminal.TEXT;
        g.enableScissor(leftPos+12,topPos+28,leftPos+imageWidth-12,topPos+imageHeight-10);
        g.drawString(font,Component.translatable("screen.orionstech.ebf.formation").append(Component.translatable(menu.value(0)>0?"screen.orionstech.ebf.formed":"screen.orionstech.ebf.unformed")),16,y,text,false);y+=16;
        g.drawString(font,Component.translatable("screen.orionstech.drill.chunk",menu.value(11),menu.value(12)),16,y,text,false);y+=16;
        Component fluid=menu.value(6)==0?Component.translatable("screen.orionstech.ebf.none"):new net.neoforged.neoforge.fluids.FluidStack(BuiltInRegistries.FLUID.byId(menu.value(6)),1000).getHoverName();
        g.drawString(font,Component.translatable("screen.orionstech.fluid_drill.fluid",fluid),16,y,text,false);y+=16;
        g.drawString(font,Component.translatable("screen.orionstech.fluid_drill.amount",menu.value(8)),16,y,text,false);y+=16;
        g.drawString(font,Component.translatable("screen.orionstech.ebf.progress",MultiblockTerminal.seconds(menu.value(1)),MultiblockTerminal.seconds(menu.value(2))),16,y,text,false);y+=16;
        long power=(menu.value(9)&0xFFFFFFFFL)|((long)menu.value(10)<<32);
        g.drawString(font,Component.translatable("screen.orionstech.drill.power",power),16,y,text,false);y+=16;
        g.drawString(font,Component.translatable("screen.orionstech.fluid_drill.status."+Math.clamp(menu.value(5),0,9)),16,y,text,false);g.disableScissor();
    }
}

