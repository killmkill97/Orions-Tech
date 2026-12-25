package dev.oriontech.neoforge.pressure;

import dev.oriontech.neoforge.client.MultiblockTerminal;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class PressureScreen extends AbstractContainerScreen<PressureMenu> {
    public PressureScreen(PressureMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        imageWidth=212;
        imageHeight=88;
    }
    @Override protected void renderBg(GuiGraphics g,float partialTick,int mouseX,int mouseY) {
        MultiblockTerminal.panel(g,leftPos,topPos,imageWidth,imageHeight);
        MultiblockTerminal.progress(g,leftPos+16,topPos+55,imageWidth-32,menu.stored(),menu.rating());
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y) {
        MultiblockTerminal.title(g,font,title);
        g.drawString(font,Component.translatable("gui.orionstech.pressure.stored",Pressure.format(menu.stored()),
                menu.rating()),16,36,MultiblockTerminal.TEXT,false);
    }
}
