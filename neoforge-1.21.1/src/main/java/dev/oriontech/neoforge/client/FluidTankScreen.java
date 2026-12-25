package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.tank.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;

public final class FluidTankScreen extends AbstractContainerScreen<FluidTankMenu> {
    private static final int PAGE_SIZE=4;
    private final List<Fluid> allFluids;
    private List<Fluid> filtered;
    private EditBox search;
    private String query="";
    private int page;
    private Button previous, next, sourceMode, trashMode;

    public FluidTankScreen(FluidTankMenu menu, Inventory inventory, Component title) {
        super(menu,inventory,title);
        imageWidth=menu.creative()?320:176; imageHeight=menu.creative()?248:177;
        inventoryLabelX=menu.creative()?79:8; inventoryLabelY=menu.creative()?153:84;
        allFluids = BuiltInRegistries.FLUID.stream().filter(f->f!=Fluids.EMPTY)
                .sorted(Comparator.comparing(f->BuiltInRegistries.FLUID.getKey(f).toString())).toList();
        filtered=allFluids;
    }
    @Override protected void init() {
        super.init();
        if(!menu.creative()) return;
        search=new EditBox(font,leftPos+8,topPos+24,304,18,Component.translatable("screen.orionstech.tank.search"));
        search.setMaxLength(128);
        search.setHint(Component.translatable("screen.orionstech.tank.search"));
        search.setValue(query);
        search.setResponder(value->{query=value;page=0;filter();});
        addRenderableWidget(search);
        sourceMode=addRenderableWidget(Button.builder(Component.translatable("screen.orionstech.tank.source"),
                button->mode(0)).bounds(leftPos+8,topPos+119,54,18).build());
        trashMode=addRenderableWidget(Button.builder(Component.translatable("screen.orionstech.tank.trash"),
                button->mode(1)).bounds(leftPos+66,topPos+119,54,18).build());
        previous=addRenderableWidget(Button.builder(Component.literal("<"),button->{page=Math.max(0,page-1);updateButtons();})
                .bounds(leftPos+134,topPos+132,28,18).build());
        next=addRenderableWidget(Button.builder(Component.literal(">"),button->{page=Math.min(pages()-1,page+1);updateButtons();})
                .bounds(leftPos+282,topPos+132,28,18).build());
        filter();
    }
    private void mode(int id) { minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id); }
    private void filter() {
        String key=query.strip().toLowerCase(Locale.ROOT);
        filtered=allFluids.stream().filter(fluid->BuiltInRegistries.FLUID.getKey(fluid).toString().toLowerCase(Locale.ROOT).contains(key)
                || new FluidStack(fluid,1).getHoverName().getString().toLowerCase(Locale.ROOT).contains(key)).toList();
        page=Math.clamp(page,0,pages()-1); updateButtons();
    }
    private int pages() { return Math.max(1,(filtered.size()+PAGE_SIZE-1)/PAGE_SIZE); }
    private void updateButtons() {
        if(previous==null) return;
        previous.active=page>0;next.active=page+1<pages();
        sourceMode.active=!SlotFilterClient.readOnly() && menu.trash();
        trashMode.active=!SlotFilterClient.readOnly() && !menu.trash();
    }
    @Override protected void containerTick() {super.containerTick();updateButtons();}
    private int rowAt(double x,double y) {
        int rx=(int)x-leftPos,ry=(int)y-topPos;
        if(rx<134||rx>=310||ry<48||ry>=128)return -1;
        int index=page*PAGE_SIZE+(ry-48)/20;
        return index<filtered.size()?index:-1;
    }
    private int fluidSlotX() { return leftPos+(menu.creative()?16:80); }
    private int fluidSlotY() { return topPos+(menu.creative()?72:28); }
    private boolean overFluidSlot(double x,double y) {
        return x>=fluidSlotX() && x<fluidSlotX()+16 && y>=fluidSlotY() && y<fluidSlotY()+16;
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if(menu.creative()&&button==0&&!SlotFilterClient.readOnly()) {
            int index=rowAt(x,y);
            if(index>=0) {
                PacketDistributor.sendToServer(new SelectTankFluidPayload(menu.containerId,BuiltInRegistries.FLUID.getKey(filtered.get(index))));
                return true;
            }
        }
        if(!SlotFilterClient.readOnly()&&(button==0||button==1)&&overFluidSlot(x,y)) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,2);return true;
        }
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if(search!=null&&search.isFocused()&&key!=256) {
            if(search.keyPressed(key,scan,modifiers)) return true;
            if(minecraft.options.keyInventory.matches(key,scan)) return true;
        }
        return super.keyPressed(key,scan,modifiers);
    }
    @Override protected void renderBg(GuiGraphics graphics,float partial,int mouseX,int mouseY) {
        ModGuiStyle.panel(graphics,leftPos,topPos,imageWidth,imageHeight);
        for(var slot:menu.slots)ModGuiStyle.slot(graphics,leftPos+slot.x,topPos+slot.y);
        int gx=fluidSlotX(),gy=fluidSlotY();
        ModGuiStyle.fluidSlot(graphics,gx,gy);
        drawFluid(graphics,menu.fluid(),gx+1,gy+1,14,14,1);
        if(overFluidSlot(mouseX,mouseY)) graphics.fill(gx,gy,gx+16,gy+16,0x66FFFFFF);
        if(menu.creative())for(int row=0;row<PAGE_SIZE;row++) {
            int index=page*PAGE_SIZE+row;if(index>=filtered.size())break;
            Fluid fluid=filtered.get(index);int x=leftPos+134,y=topPos+48+row*20;
            boolean hovered=mouseX>=x&&mouseX<x+176&&mouseY>=y&&mouseY<y+20;
            graphics.fill(x,y,x+176,y+19,hovered?0xFFB2B2B2:0xFFA3A3A3);
            drawFluid(graphics,new FluidStack(fluid,1),x+2,y+2,15,15,1);
            graphics.drawString(font,font.plainSubstrByWidth(new FluidStack(fluid,1).getHoverName().getString(),150),x+21,y+6,0xFF202020,false);
        }
    }
    @Override protected void renderLabels(GuiGraphics graphics,int mouseX,int mouseY) {
        graphics.drawString(font,title,8,7,0xFF404040,false);
        FluidStack fluid=menu.fluid();
        String name=menu.trash()?Component.translatable("screen.orionstech.tank.trash").getString():fluid.isEmpty()
                ?Component.translatable("screen.orionstech.tank.empty").getString():fluid.getHoverName().getString();
        if(menu.creative()) {
            graphics.drawString(font,font.plainSubstrByWidth(name,114),8,49,0xFF404040,false);
            graphics.drawString(font,Component.translatable(menu.trash()?"screen.orionstech.tank.discard":"screen.orionstech.tank.infinite"),46,77,0xFF404040,false);
        } else {
            graphics.drawCenteredString(font,Component.translatable("screen.orionstech.tank.fluid"),88,17,0xFF404040);
            graphics.drawCenteredString(font,font.plainSubstrByWidth(name,160),88,54,0xFF404040);
        }
        graphics.drawString(font,playerInventoryTitle,inventoryLabelX,inventoryLabelY,0xFF404040,false);
        if(menu.creative()) {
            String pagination=(page+1)+" / "+pages()+" ("+filtered.size()+")";
            graphics.drawCenteredString(font,pagination,222,137,0xFF404040);
        }
    }
    @Override public void render(GuiGraphics graphics,int mouseX,int mouseY,float partial) {
        super.render(graphics,mouseX,mouseY,partial);
        if(overFluidSlot(mouseX,mouseY)) {
            FluidStack fluid=menu.fluid();
            Component label=Component.translatable(menu.trash()?"screen.orionstech.tank.trash":"screen.orionstech.tank.empty");
            if(!fluid.isEmpty())label=fluid.getHoverName();
            Component amount;
            if(menu.creative()) amount=Component.translatable(menu.trash()?"screen.orionstech.tank.discard":
                    fluid.isEmpty()?"screen.orionstech.tank.empty":"screen.orionstech.tank.infinite_amount");
            else amount=Component.translatable("screen.orionstech.tank.amount",
                    String.format(Locale.ROOT,"%,d",menu.amount()),String.format(Locale.ROOT,"%,d",menu.capacity()));
            var lines=new ArrayList<Component>(List.of(label,amount));
            FluidTooltip.append(lines,fluid);
            lines.add(Component.translatable("screen.orionstech.tank.container_hint"));
            graphics.renderComponentTooltip(font,FluidSlotFilterClient.tooltip(this,0,lines),mouseX,mouseY);
            return;
        }
        int index=menu.creative()?rowAt(mouseX,mouseY):-1;
        if(index>=0) {
            FluidStack fluid=new FluidStack(filtered.get(index),1);
            graphics.renderComponentTooltip(font,List.of(fluid.getHoverName(),Component.literal(BuiltInRegistries.FLUID.getKey(fluid.getFluid()).toString()),FluidTooltip.temperature(fluid)),mouseX,mouseY);
        } else renderTooltip(graphics,mouseX,mouseY);
    }
    public static void drawFluid(GuiGraphics graphics,FluidStack fluid,int x,int y,int width,int height,float ratio) {
        drawFluid(graphics, fluid, x, y, width, height, ratio, 1);
    }

    public static void drawFluid(GuiGraphics graphics,FluidStack fluid,int x,int y,int width,int height,float ratio,float opacity) {
        if(fluid.isEmpty()||ratio<=0)return;
        var ext=IClientFluidTypeExtensions.of(fluid.getFluid());var texture=ext.getStillTexture(fluid);
        var sprite=Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS)
                .apply(texture==null?ResourceLocation.withDefaultNamespace("block/water_still"):texture);
        int tint=ext.getTintColor(fluid);float alpha=(tint>>>24)/255F;if(alpha==0)alpha=1;
        int filled=Math.max(1,Math.round(height*Math.clamp(ratio,0F,1F)));
        var waterStill=ResourceLocation.withDefaultNamespace("block/water_still");
        var waterFlow=ResourceLocation.withDefaultNamespace("block/water_flow");
        if(opacity == 1 && (texture==null||waterStill.equals(texture)||waterFlow.equals(texture))){
            graphics.setColor(1,1,1,1);
            graphics.fill(x,y+height-filled,x+width,y+height,0xFF000000|(tint&0x00FFFFFF));
        }
        if (opacity < 1) {
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        }
        graphics.setColor(((tint>>16)&255)/255F,((tint>>8)&255)/255F,(tint&255)/255F,alpha * opacity);
        graphics.blit(x,y+height-filled,0,width,filled,sprite);
        if (opacity < 1) com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        graphics.setColor(1,1,1,1);
    }
}
