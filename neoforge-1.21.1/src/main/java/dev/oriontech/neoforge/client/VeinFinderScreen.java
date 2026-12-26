package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.drill.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;
import java.util.*;

public final class VeinFinderScreen extends AbstractContainerScreen<VeinFinderMenu> {
    private static final int GRID_X=10,GRID_Y=36;
    private int cell=28;
    private net.minecraft.client.gui.components.Button modeButton;
    private final ItemStack[] icons=new ItemStack[VeinFinderData.COUNT];
    private VeinFinderData iconSource;
    public VeinFinderScreen(VeinFinderMenu menu,Inventory inv,Component title){
        super(menu,inv,title);updateIcons();
    }
    private Component modeLabel(){return Component.translatable(menu.survey().fluids()?"screen.orionstech.vein_finder.mode.fluids":"screen.orionstech.vein_finder.mode.minerals");}
    private void updateIcons(){var source=menu.survey();if(iconSource==source)return;for(int i=0;i<icons.length;i++){var data=source.cells().get(i);icons[i]=data.present()?new ItemStack(source.fluids()?BuiltInRegistries.FLUID.get(data.ore()).getBucket():BuiltInRegistries.ITEM.get(data.ore())):ItemStack.EMPTY;}iconSource=source;}
    @Override protected void init(){cell=Math.clamp(Math.min((width-24)/VeinFinderData.SIDE,(height-84)/VeinFinderData.SIDE),20,32);imageWidth=cell*VeinFinderData.SIDE+20;imageHeight=cell*VeinFinderData.SIDE+80;super.init();modeButton=addRenderableWidget(net.minecraft.client.gui.components.Button.builder(modeLabel(),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0)).bounds(leftPos+10,topPos+imageHeight-38,imageWidth-20,18).build());}
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        updateIcons();
        ModGuiStyle.panel(g,leftPos,topPos,imageWidth,imageHeight);
        for(int i=0;i<icons.length;i++){
            int x=leftPos+GRID_X+(i%VeinFinderData.SIDE)*cell,y=topPos+GRID_Y+(i/VeinFinderData.SIDE)*cell;var data=menu.survey().cells().get(i);
            g.fill(x,y,x+cell,y+cell,ModGuiStyle.SLOT_BORDER);g.fill(x+1,y+1,x+cell-1,y+cell-1,data.present()?0xFFB8B8B8:0xFFAAAAAA);
            if(i==VeinFinderData.COUNT/2){g.fill(x,y,x+cell,y+1,0xFF007C91);g.fill(x,y+cell-1,x+cell,y+cell,0xFF007C91);g.fill(x,y,x+1,y+cell,0xFF007C91);g.fill(x+cell-1,y,x+cell,y+cell,0xFF007C91);}
            if(!data.present())continue;
            float iconScale=Math.min(1,(cell-11)/16f);int size=Math.round(16*iconScale);
            g.pose().pushPose();g.pose().translate(x+(cell-size)/2f,y+2,0);g.pose().scale(iconScale,iconScale,1);g.renderItem(icons[i],0,0);g.pose().popPose();
            var label=Component.translatable(menu.survey().fluids()?"screen.orionstech.vein_finder.fluid_rate":data.density().translation());float scale=Math.min(.75f,(cell-3)/(float)Math.max(1,font.width(label)));
            g.pose().pushPose();g.pose().translate(x+(cell-font.width(label)*scale)/2,y+cell-8,0);g.pose().scale(scale,scale,1);g.drawString(font,label,0,0,0xFF303030,false);g.pose().popPose();
        }
        if(minecraft.player!=null){
            var pos=minecraft.player.getPosition(partial);var marker=VeinFinderTracking.marker(menu.survey(),pos.x,pos.z,minecraft.player.getViewYRot(partial));
            if(marker.inside()){
                g.enableScissor(leftPos+GRID_X,topPos+GRID_Y,leftPos+GRID_X+cell*VeinFinderData.SIDE,topPos+GRID_Y+cell*VeinFinderData.SIDE);
                g.pose().pushPose();g.pose().translate(leftPos+GRID_X+marker.x()*cell,topPos+GRID_Y+marker.y()*cell,300);g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(marker.rotation()));
                int border=0xFF101010,arrow=0xFF00E5FF;
                g.fill(-2,0,2,5,border);g.fill(-4,-1,4,1,border);g.fill(-3,-3,3,-1,border);g.fill(-2,-4,2,-3,border);g.fill(-1,-5,1,-4,border);
                g.fill(-1,-3,1,4,arrow);g.fill(-2,-1,2,1,arrow);g.pose().popPose();g.disableScissor();
            }
        }
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawString(font,title,10,8,0xFF303030,false);var north=Component.translatable("screen.orionstech.vein_finder.north");g.drawString(font,north,imageWidth-10-font.width(north),8,0xFF404040,false);
        g.drawString(font,Component.translatable("screen.orionstech.vein_finder.center",menu.survey().centerX(),menu.survey().centerZ()),10,22,0xFF404040,false);
        var footer=Component.translatable(menu.survey().supported()?(menu.survey().fluids()?"screen.orionstech.vein_finder.fluid_legend":"screen.orionstech.vein_finder.legend"):(menu.survey().fluids()?"command.orionstech.fluid_chunk.dimension":"command.orionstech.mineral_chunk.dimension"));
        g.drawString(font,font.plainSubstrByWidth(footer.getString(),imageWidth-20),10,imageHeight-14,0xFF404040,false);
    }
    private int hovered(double x,double y){int col=(int)Math.floor((x-leftPos-GRID_X)/cell),row=(int)Math.floor((y-topPos-GRID_Y)/cell);return col<0||row<0||col>=VeinFinderData.SIDE||row>=VeinFinderData.SIDE?-1:row*VeinFinderData.SIDE+col;}
    @Override public boolean isPauseScreen(){return false;}
    @Override public boolean keyPressed(int key,int scan,int modifiers){return VeinFinderMovement.key(key,scan,true)||super.keyPressed(key,scan,modifiers);}
    @Override public boolean keyReleased(int key,int scan,int modifiers){return VeinFinderMovement.key(key,scan,false)||super.keyReleased(key,scan,modifiers);}
    @Override public void removed(){VeinFinderMovement.release();super.removed();}
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        if(modeButton!=null)modeButton.setMessage(modeLabel());super.render(g,mx,my,partial);int index=hovered(mx,my);if(index<0)return;
        var survey=menu.survey();var data=survey.cells().get(index);var lines=new ArrayList<Component>();
        lines.add(Component.translatable("screen.orionstech.drill.chunk",survey.chunkX(index),survey.chunkZ(index)));
        if(data.present()){lines.add(survey.fluids()?new net.neoforged.neoforge.fluids.FluidStack(BuiltInRegistries.FLUID.get(data.ore()),1000).getHoverName():icons[index].isEmpty()?Component.literal(data.ore().toString()):icons[index].getHoverName());lines.add(Component.translatable(survey.fluids()?"screen.orionstech.vein_finder.fluid_rate":data.density().translation()));}
        else lines.add(Component.translatable(survey.supported()?"screen.orionstech.vein_finder.empty":(survey.fluids()?"command.orionstech.fluid_chunk.dimension":"command.orionstech.mineral_chunk.dimension")));
        g.renderComponentTooltip(font,lines,mx,my);
    }
}

