package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.generator.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import java.util.*;

public final class GeneratorScreen extends AbstractContainerScreen<GeneratorMenu> {
    public GeneratorScreen(GeneratorMenu menu, Inventory inventory, Component title) { super(menu, inventory, title); imageWidth=176; imageHeight=166; inventoryLabelY=73; }
    private boolean overFuel(double x, double y) { return x>=leftPos+16&&x<leftPos+32&&y>=topPos+28&&y<topPos+44; }
    @Override protected void renderBg(GuiGraphics graphics, float partial, int mx, int my) {
        ModGuiStyle.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        for (var slot : menu.slots) ModGuiStyle.slot(graphics, leftPos+slot.x, topPos+slot.y);
        ModGuiStyle.fluidSlot(graphics, leftPos+16, topPos+28);
        FluidTankScreen.drawFluid(graphics, menu.fluid(), leftPos+17, topPos+29, 14, 14, 1);
    }
    @Override protected void renderLabels(GuiGraphics graphics, int mx, int my) {
        graphics.drawString(font, title, 8, 6, 0xFF404040, false);
        graphics.drawString(font, Component.translatable("screen.orionstech.generator.energy",menu.energy(),menu.capacity()), 43, 23, 0xFF404040, false);
        graphics.drawString(font, Component.translatable("screen.orionstech.generator.parallel",menu.parallels(),menu.generated()), 43, 36, 0xFF404040, false);
        String status=switch(menu.status()){case 0->"running";case 1->"fuel";case 3->"full";case 4->"insufficient";case 5->"tier";case 6->"manual";default->"idle";};
        graphics.drawString(font, Component.translatable("screen.orionstech.generator."+status),8,51,0xFF404040,false);
        graphics.drawString(font, Component.translatable("screen.orionstech.generator.face",Component.translatable("direction.orionstech."+menu.output().getName())),8,62,0xFF404040,false);
        graphics.drawString(font, playerInventoryTitle, 8, inventoryLabelY, 0xFF404040, false);
    }
    @Override public void render(GuiGraphics graphics,int mx,int my,float partial) {
        super.render(graphics,mx,my,partial);
        if (overFuel(mx,my)) {var fluid=menu.fluid();var lines=new java.util.ArrayList<Component>(List.of(fluid.isEmpty()?Component.translatable("screen.orionstech.tank.empty"):fluid.getHoverName(),
                Component.translatable("screen.orionstech.tank.amount",menu.amount(),GeneratorBlockEntity.FUEL_CAPACITY)));FluidTooltip.append(lines,fluid);if(menu.remainingFuelEnergy()>0)lines.add(Component.translatable("screen.orionstech.generator.remaining",menu.remainingFuelEnergy()));lines.add(Component.translatable("screen.orionstech.tank.container_hint"));graphics.renderComponentTooltip(font,FluidSlotFilterClient.tooltip(this,0,lines),mx,my);}
        else renderTooltip(graphics,mx,my);
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if ((button==0||button==1)&&overFuel(x,y)) { minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0); return true; }
        return super.mouseClicked(x,y,button);
    }
}


