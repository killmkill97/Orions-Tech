package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.pump.PumpMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import java.util.List;

public final class PumpScreen extends AbstractContainerScreen<PumpMenu> {
    public PumpScreen(PumpMenu menu,Inventory inventory,Component title){super(menu,inventory,title);imageWidth=176;imageHeight=177;inventoryLabelY=84;}
    private boolean over(double x,double y){return x>=leftPos+80&&x<leftPos+96&&y>=topPos+28&&y<topPos+44;}
    @Override protected void renderBg(GuiGraphics g,float partial,int x,int y){ModGuiStyle.panel(g,leftPos,topPos,imageWidth,imageHeight);for(var slot:menu.slots)ModGuiStyle.slot(g,leftPos+slot.x,topPos+slot.y);ModGuiStyle.fluidSlot(g,leftPos+80,topPos+28);FluidTankScreen.drawFluid(g,menu.fluid(),leftPos+81,topPos+29,14,14,1);}
    @Override protected void renderLabels(GuiGraphics g,int x,int y){g.drawString(font,title,8,7,0x404040,false);g.drawCenteredString(font,menu.fluid().isEmpty()?Component.translatable("screen.orionstech.tank.empty"):menu.fluid().getHoverName(),88,55,0x404040);g.drawString(font,playerInventoryTitle,8,84,0x404040,false);}
    @Override public boolean mouseClicked(double x,double y,int button){if((button==0||button==1)&&over(x,y)){minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0);return true;}return super.mouseClicked(x,y,button);}
    @Override public void render(GuiGraphics g,int x,int y,float partial){super.render(g,x,y,partial);if(over(x,y)){var fluid=menu.fluid();var lines=new java.util.ArrayList<Component>(List.of(fluid.isEmpty()?Component.translatable("screen.orionstech.tank.empty"):fluid.getHoverName(),Component.translatable("screen.orionstech.tank.amount",fluid.getAmount(),"8,000")));FluidTooltip.append(lines,fluid);g.renderComponentTooltip(font,FluidSlotFilterClient.tooltip(this,0,lines),x,y);}else renderTooltip(g,x,y);}
}
