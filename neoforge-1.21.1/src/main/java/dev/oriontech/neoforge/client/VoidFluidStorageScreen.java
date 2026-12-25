package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.voidfluidstorage.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;

public final class VoidFluidStorageScreen extends AbstractContainerScreen<VoidFluidStorageMenu> {
    private static final ResourceLocation SCROLLER=ResourceLocation.withDefaultNamespace("container/creative_inventory/scroller");
    private boolean dragging;
    public VoidFluidStorageScreen(VoidFluidStorageMenu menu,Inventory inventory,Component title){super(menu,inventory,title);imageWidth=240;imageHeight=300;inventoryLabelY=206;}
    private int at(double x,double y){int a=(int)Math.floor((x-leftPos-8)/18),b=(int)Math.floor((y-topPos-22)/18);return a>=0&&a<12&&b>=0&&b<10?b*12+a:-1;}
    private void scroll(int row){if(menu.view.scroll(row))PacketDistributor.sendToServer(new FluidStoragePackets.Request(menu.containerId,menu.session,menu.view.epoch,menu.view.row,-1,0,false,0));}
    private void drag(double y){scroll((int)Math.round((y-topPos-26)*20/164));}
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){scroll(menu.view.row-(int)Math.signum(vertical)*(hasShiftDown()?10:1));return true;}
    @Override public boolean mouseClicked(double x,double y,int button){
        if(button==0&&x>=leftPos+226&&x<leftPos+238&&y>=topPos+22&&y<topPos+202){dragging=true;drag(y);return true;}
        int slot=at(x,y);if(slot>=0){
            if(!SlotFilterClient.readOnly()&&(button==0||button==1)&&menu.view.loaded[slot])PacketDistributor.sendToServer(new FluidStoragePackets.Request(menu.containerId,menu.session,menu.view.epoch,menu.view.row,slot,button,hasShiftDown(),menu.view.keyVersions[slot]));
            return true;
        }return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy){if(dragging){drag(y);return true;}return super.mouseDragged(x,y,button,dx,dy);}
    @Override public boolean mouseReleased(double x,double y,int button){if(dragging){dragging=false;return true;}return super.mouseReleased(x,y,button);}
    @Override protected void renderBg(GuiGraphics g,float partial,int mouseX,int mouseY){
        ModGuiStyle.panel(g,leftPos,topPos,imageWidth,imageHeight);
        for(var slot:menu.slots)ModGuiStyle.slot(g,leftPos+slot.x,topPos+slot.y);
        for(int i=0;i<120;i++){
            int x=leftPos+8+i%12*18,y=topPos+22+i/12*18;ModGuiStyle.fluidSlot(g,x,y);
            if(!menu.view.loaded[i]){g.fill(x+5,y+7,x+11,y+9,0xFF696969);continue;}
            var icon=menu.view.icons[i];if(icon.isEmpty())continue;FluidTankScreen.drawFluid(g,icon,x,y,16,16,1);
            String count=format(menu.view.amounts[i]);float scale=Math.min(1F,16F/Math.max(1,font.width(count)));
            g.pose().pushPose();g.pose().translate(x+17,y+17-8*scale,210);g.pose().scale(scale,scale,1);g.drawString(font,count,-font.width(count),0,0xFFFFFFFF,true);g.pose().popPose();
            if(menu.view.simplified[i])g.fill(x,y,x+3,y+3,0xFFFFAA00);
        }
        g.fill(leftPos+226,topPos+21,leftPos+238,topPos+203,ModGuiStyle.SLOT_BORDER);
        g.fill(leftPos+227,topPos+22,leftPos+238,topPos+202,0xFF8B8B8B);
        g.fill(leftPos+227,topPos+22,leftPos+237,topPos+23,0xFF555555);
        int thumb=topPos+23+(int)Math.round(menu.view.row*164.0/20);g.blitSprite(SCROLLER,leftPos+226,thumb,12,15);
    }
    public static String format(int amount){if(amount<10000)return Integer.toString(amount);if(amount<1000000)return String.format(Locale.ROOT,"%.1fK",amount/1000.0);if(amount<1000000000)return String.format(Locale.ROOT,"%.1fM",amount/1000000.0);return String.format(Locale.ROOT,"%.2fB",amount/1000000000.0);}
    @Override protected void renderLabels(GuiGraphics g,int x,int y){g.drawString(font,title,8,7,0x373737,false);g.drawString(font,(menu.view.row+1)+"–"+(menu.view.row+10)+" / 30",153,7,0x555555,false);g.drawString(font,playerInventoryTitle,35,206,0x373737,false);}
    @Override public void render(GuiGraphics g,int x,int y,float partial){super.render(g,x,y,partial);int slot=at(x,y);
        if(slot>=0){int sx=leftPos+8+slot%12*18,sy=topPos+22+slot/12*18;renderSlotHighlight(g,sx,sy,0);}
        else renderTooltip(g,x,y);
        if(slot>=0&&menu.view.loaded[slot]&&!menu.view.icons[slot].isEmpty()){
            var lines=new ArrayList<Component>();lines.add(menu.view.icons[slot].getHoverName());lines.add(Component.translatable("gui.orionstech.fluid_storage.quantity",String.format(Locale.ROOT,"%,d",menu.view.amounts[slot])));
            if(menu.view.simplified[slot])lines.add(Component.translatable("gui.orionstech.storage.simplified").withStyle(net.minecraft.ChatFormatting.GOLD));
            else FluidTooltip.append(lines,menu.view.icons[slot]);
            lines.add(Component.translatable("gui.orionstech.fluid_storage.container_hint"));
            g.renderComponentTooltip(font,lines,x,y);
        }
    }
}

