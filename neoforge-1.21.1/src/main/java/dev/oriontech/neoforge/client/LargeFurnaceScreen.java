package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.largefurnace.LargeFurnaceMenu;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;


/** 공통 GUI 패널 안의 텍스트 전용 터미널. 전압은 해치로 결정한다. */
public final class LargeFurnaceScreen extends AbstractContainerScreen<LargeFurnaceMenu> {
    private Button modeButton;
    public LargeFurnaceScreen(LargeFurnaceMenu m,Inventory i,Component title){super(m,i,title);imageWidth=320;imageHeight=184;}
    private Component modeLabel(){return Component.translatable("screen.orionstech.large_furnace.mode."+(menu.value(11)!=0?"alloy":"smelting"));}
    @Override protected void init(){
        super.init();
        modeButton=addRenderableWidget(Button.builder(modeLabel(),button->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0))
                .bounds(leftPos+16,topPos+150,imageWidth-32,18)
                .tooltip(Tooltip.create(Component.translatable("screen.orionstech.large_furnace.mode.hint"))).build());
        updateModeButton();
    }
    @Override protected void containerTick(){super.containerTick();updateModeButton();}
    private void updateModeButton(){if(modeButton!=null){modeButton.setMessage(modeLabel());modeButton.active=menu.value(12)!=0;}}
    @Override protected void renderBg(GuiGraphics g,float p,int mx,int my){
        MultiblockTerminal.panel(g, leftPos, topPos, imageWidth, imageHeight);
        MultiblockTerminal.progress(g, leftPos + 16, topPos + 130, imageWidth - 32, menu.value(1), menu.value(2));
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        MultiblockTerminal.title(g, font, title);int y=36;final int text=MultiblockTerminal.TEXT;
        g.drawString(font,Component.translatable("screen.orionstech.ebf.formation").append(Component.translatable(menu.value(0)>0?"screen.orionstech.ebf.formed":"screen.orionstech.ebf.unformed")),16,y,text,false);y+=16;
        Component recipe=Component.translatable("screen.orionstech.ebf.none");
        if(menu.value(2)>0)recipe=BuiltInRegistries.ITEM.byId(menu.value(6)).getDescription().copy().append(" -> ").append(BuiltInRegistries.ITEM.byId(menu.value(7)).getDescription());
        // 긴 모드 아이템 이름도 터미널 밖으로 넘치지 않는다.
        g.enableScissor(leftPos+12,topPos+28,leftPos+imageWidth-12,topPos+imageHeight-10);
        g.drawString(font,Component.translatable("screen.orionstech.ebf.processing").append(recipe),16,y,text,false);y+=16;
        String progressSeconds=MultiblockTerminal.seconds(menu.value(1));
        String durationSeconds=MultiblockTerminal.seconds(menu.value(2));
        g.drawString(font,Component.translatable("screen.orionstech.ebf.progress",progressSeconds,durationSeconds),16,y,text,false);y+=16;
        g.drawString(font,Component.translatable("screen.orionstech.large_furnace.parallel",menu.value(3),menu.value(4)),16,y,text,false);y+=16;
        long power=(menu.value(9)&0xFFFFL)|((menu.value(10)&0xFFFFL)<<16);
        g.drawString(font,Component.translatable("screen.orionstech.large_furnace.power",menu.value(8),power),16,y,text,false);y+=16;
        g.drawString(font,Component.translatable("screen.orionstech.large_furnace.status."+Math.clamp(menu.value(5),0,6)),16,y,text,false);g.disableScissor();
    }
}
