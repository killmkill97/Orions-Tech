package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.coke.CokeOvenMenu;
import dev.oriontech.neoforge.registry.ModPetroleum;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.List;

public final class CokeOvenScreen extends AbstractContainerScreen<CokeOvenMenu>{
    public CokeOvenScreen(CokeOvenMenu menu,Inventory inventory,Component title){super(menu,inventory,title);imageWidth=236;imageHeight=225;inventoryLabelY=130;}
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        MultiblockTerminal.panel(g,leftPos,topPos,imageWidth,imageHeight,126);
        for(var slot:menu.slots)ModGuiStyle.slot(g,leftPos+slot.x,topPos+slot.y);
        ModGuiStyle.fluidSlot(g,leftPos+201,topPos+49);
        if(menu.batchFluid()>0||menu.fluidAmount()>0)FluidTankScreen.drawFluid(g,new FluidStack(ModPetroleum.COAL_TAR.fluid().get(),1),leftPos+202,topPos+50,14,14,1);
        MultiblockTerminal.progress(g, leftPos + 16, topPos + 107, imageWidth - 32, menu.progress(), menu.duration());
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        MultiblockTerminal.title(g, font, title);
        g.drawString(font,Component.translatable("screen.orionstech.steam_furnace.inputs"),25,35,MultiblockTerminal.TEXT,false);
        g.drawString(font,Component.translatable("screen.orionstech.steam_furnace.outputs"),175,35,MultiblockTerminal.TEXT,false);
        String state=menu.formed()?"formed":"unformed";String status=menu.status()==1?"running":menu.status()==0?"idle":"stopped";
        g.drawString(font,Component.translatable("screen.orionstech.coke_oven."+state).append(" · ").append(Component.translatable("screen.orionstech.coke_oven."+status)),16,72,MultiblockTerminal.TEXT,false);
        if(menu.status()>=2)g.drawString(font,Component.translatable("screen.orionstech.coke_oven.reason."+menu.status()),16,85,MultiblockTerminal.TEXT,false);
        String remaining = menu.duration() > 0 ? MultiblockTerminal.seconds(Math.max(0, menu.duration() - menu.progress())) : "--";
        g.drawString(font, Component.translatable("screen.orionstech.recipe_multiblock.remaining", remaining), 16, 96, MultiblockTerminal.TEXT, false);
        g.drawString(font,playerInventoryTitle,38,inventoryLabelY,MultiblockTerminal.TITLE,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){super.render(g,mx,my,partial);renderTooltip(g,mx,my);
        if((menu.batchFluid()>0||menu.fluidAmount()>0)&&mx>=leftPos+201&&mx<leftPos+217&&my>=topPos+49&&my<topPos+65){var fluid=new FluidStack(ModPetroleum.COAL_TAR.fluid().get(),1);var lines=new java.util.ArrayList<Component>(List.of(fluid.getHoverName(),Component.translatable("screen.orionstech.coke_oven.fluid",menu.fluidAmount())));FluidTooltip.append(lines,fluid);lines.add(Component.translatable("screen.orionstech.coke_oven.hatch_hint"));g.renderComponentTooltip(font,lines,mx,my);}
    }
}
