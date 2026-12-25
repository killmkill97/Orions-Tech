package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.trash.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.network.PacketDistributor;

public final class TrashScreen extends AbstractContainerScreen<TrashMenu> {
    private Button items,fluids;
    public TrashScreen(TrashMenu menu,Inventory inventory,Component title){super(menu,inventory,title);imageWidth=176;imageHeight=226;inventoryLabelY=132;}
    private Component mode(boolean fluid){return Component.translatable(menu.whitelist(fluid)?"gui.orionstech.arm.whitelist":"gui.orionstech.arm.blacklist");}
    @Override protected void init(){
        super.init();items=button(false,24);fluids=button(true,70);refresh();
    }
    private Button button(boolean fluid,int y){return addRenderableWidget(Button.builder(mode(fluid),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,fluid?1:0)).bounds(leftPos+88,topPos+y,80,18).tooltip(Tooltip.create(Component.translatable("gui.orionstech.trash.mode_hint"))).build());}
    private void refresh(){items.active=fluids.active=!SlotFilterClient.readOnly();items.setMessage(mode(false));fluids.setMessage(mode(true));}
    @Override protected void containerTick(){super.containerTick();refresh();}
    @Override protected void renderBg(GuiGraphics g,float partial,int x,int y){
        ModGuiStyle.panel(g,leftPos,topPos,imageWidth,imageHeight);for(var slot:menu.slots)ModGuiStyle.slot(g,leftPos+slot.x,topPos+slot.y);
        for(int i=0;i<9;i++){ModGuiStyle.fluidSlot(g,leftPos+8+i*18,topPos+90);FluidTankScreen.drawFluid(g,menu.fluid(i),leftPos+9+i*18,topPos+91,14,14,1);}
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y){
        g.drawString(font,title,8,8,0x373737,false);g.drawString(font,Component.translatable("gui.orionstech.trash.items"),8,29,0x373737,false);g.drawString(font,Component.translatable("gui.orionstech.trash.fluids"),8,75,0x373737,false);
        g.drawString(font,Component.translatable("gui.orionstech.trash.hint"),8,116,0x373737,false);g.drawString(font,playerInventoryTitle,8,132,0x373737,false);
    }
    private int fluidAt(double x,double y){if(y<topPos+90||y>=topPos+106)return -1;for(int i=0;i<9;i++)if(x>=leftPos+8+i*18&&x<leftPos+24+i*18)return i;return -1;}
    private int itemAt(double x,double y){for(int i=0;i<9;i++){var slot=menu.slots.get(i);if(x>=leftPos+slot.x&&x<leftPos+slot.x+16&&y>=topPos+slot.y&&y<topPos+slot.y+16)return i;}return -1;}
    private void send(int slot,ItemStack item,FluidStack fluid){PacketDistributor.sendToServer(new TrashFilterPayload(menu.containerId,slot,item,fluid));}
    @Override public boolean mouseClicked(double x,double y,int button){
        if (SlotFilterClient.readOnly()) return true;
        int slot=fluidAt(x,y);if(slot>=0&&(button==0||button==1)){
            var stack=menu.getCarried();var fluid=button==1?FluidStack.EMPTY:FluidUtil.getFluidContained(stack).orElse(FluidStack.EMPTY);
            if(button==1||stack.isEmpty()||!fluid.isEmpty())send(slot+9,ItemStack.EMPTY,fluid);
            return true;
        }
        return super.mouseClicked(x,y,button);
    }
    public boolean dropItem(ItemStack stack,int x,int y){int slot=itemAt(x,y);if(SlotFilterClient.readOnly()||slot<0||stack.isEmpty())return false;send(slot,stack.copyWithCount(1),FluidStack.EMPTY);return true;}
    public boolean dropFluid(FluidStack stack,int x,int y){int slot=fluidAt(x,y);if(SlotFilterClient.readOnly()||slot<0||stack.isEmpty())return false;send(slot+9,ItemStack.EMPTY,stack.copyWithAmount(1));return true;}
    @Override public void render(GuiGraphics g,int x,int y,float partial){
        super.render(g,x,y,partial);int slot=fluidAt(x,y),item=itemAt(x,y);
        if(slot>=0){var fluid=menu.fluid(slot);var lines=new java.util.ArrayList<Component>();if(!fluid.isEmpty()){lines.add(fluid.getHoverName());lines.add(FluidTooltip.temperature(fluid));}lines.add(Component.translatable("gui.orionstech.trash.ghost"));g.renderTooltip(font,lines,java.util.Optional.empty(),x,y);}
        else if(item>=0){var stack=menu.slots.get(item).getItem();var lines=new java.util.ArrayList<Component>();if(!stack.isEmpty())lines.addAll(net.minecraft.client.gui.screens.Screen.getTooltipFromItem(minecraft,stack));lines.add(Component.translatable("gui.orionstech.trash.ghost"));g.renderTooltip(font,lines,java.util.Optional.empty(),x,y);}
        else renderTooltip(g,x,y);
    }
}
