package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.me.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.fluids.*;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;

/** Filter configuration and live ME buffers are shown on separate pages. */
public final class MeDeviceScreen extends AbstractContainerScreen<MeDeviceMenu> {
    private EditBox amount;
    private Button absorb,pageFilters,pageBuffer;

    public MeDeviceScreen(MeDeviceMenu menu,Inventory inv,Component title){
        super(menu,inv,title);
        boolean pattern=menu.kind==MeHatches.Kind.PATTERN;
        imageWidth=pattern?176:194;imageHeight=pattern?223:239;inventoryLabelY=pattern?130:145;
    }

    private static Component text(String key){return Component.translatable("gui.orionstech.me."+key);}
    private void send(int slot,int action,long value,MeKey key){PacketDistributor.sendToServer(new MeDevicePackets.Edit(menu.containerId,menu.session,slot,action,value,key==null?new net.minecraft.nbt.CompoundTag():key.save(minecraft.level.registryAccess())));}
    @Override protected void init(){
        super.init();
        if(menu.kind==MeHatches.Kind.PATTERN){
            absorb=addRenderableWidget(Button.builder(text("absorb"),b->send(menu.selected,2,menu.absorb?0:1,null)).bounds(leftPos+8,topPos+89,160,18).build());
        }else{
            pageFilters=addRenderableWidget(Button.builder(text("page_filters"),b->{menu.page=0;send(0,5,0,null);}).bounds(leftPos+8,topPos+100,80,18).build());
            pageBuffer=addRenderableWidget(Button.builder(text("page_buffer"),b->{menu.page=1;send(0,5,1,null);}).bounds(leftPos+90,topPos+100,80,18).build());
            if(menu.kind.input() && !SlotFilterClient.readOnly()){
                amount=new EditBox(font,leftPos+8,topPos+122,88,18,text("target"));
                amount.setFilter(v->v.length()<7&&(v.isEmpty()||v.chars().allMatch(Character::isDigit)));
                amount.setValue("1");addRenderableWidget(amount);
                addRenderableWidget(Button.builder(text("set_target"),b->{try{send(menu.selected,1,Long.parseLong(amount.getValue()),null);}catch(NumberFormatException ignored){}}).bounds(leftPos+100,topPos+121,70,20).build());
            }
        }
    }

    boolean showingFilters() { return menu.kind != MeHatches.Kind.PATTERN && menu.page == 0; }
    void clearFilters() { send(0, MeDevicePackets.CLEAR_FILTERS, 0, null); }
    private int filterHit(double x,double y){
        if(menu.kind==MeHatches.Kind.PATTERN||menu.page!=0)return -1;
        for(int i=0;i<MeBuffer.TYPES;i++){int sx=leftPos+8+i%9*18,sy=topPos+25+i/9*18;if(x>=sx&&x<sx+16&&y>=sy&&y<sy+16)return i;}
        return -1;
    }
    private int patternHit(double x,double y){for(int i=0;i<18;i++){int sx=leftPos+8+i%9*18,sy=topPos+27+i/9*24;if(x>=sx&&x<sx+16&&y>=sy&&y<sy+16)return i;}return -1;}

    public boolean dropGhost(MeKey key,int x,int y){int slot=filterHit(x,y);if(SlotFilterClient.readOnly()||slot<0||key==null||key.isFluid()!=menu.kind.fluid())return false;send(slot,0,0,key);return true;}

    @Override public boolean mouseClicked(double x,double y,int button){
        if (SlotFilterClient.readOnly()) return super.mouseClicked(x, y, button);
        if(menu.kind==MeHatches.Kind.PATTERN){int slot=patternHit(x,y);if(slot>=0)menu.selected=slot;return super.mouseClicked(x,y,button);}
        if(menu.page==0){int slot=filterHit(x,y);if(slot>=0){menu.selected=slot;if(button<=1){if(hasShiftDown()){send(slot,0,0,null);return true;}var carried=menu.getCarried();MeKey key=menu.kind.fluid()?MeKey.of(FluidUtil.getFluidContained(carried).orElse(FluidStack.EMPTY)):MeKey.of(carried);if(key!=null)send(slot,0,0,key);if(amount!=null)amount.setValue(Long.toString(menu.views[slot].getLong("target")));return true;}}
        }else if(menu.kind.fluid()){
            for(int i=0;i<MeBuffer.TYPES;i++){int sx=leftPos+8+i%9*18,sy=topPos+25+i/9*18;if(x>=sx&&x<sx+16&&y>=sy&&y<sy+16){menu.selected=i;if(button<=1){send(i,4,1000,null);return true;}}}
        }
        return super.mouseClicked(x,y,button);
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        ModGuiStyle.panel(g,leftPos,topPos,imageWidth,imageHeight);
        for(var slot:menu.slots){if(menu.kind!=MeHatches.Kind.PATTERN&&slot.index<MeBuffer.TYPES&&menu.kind!=MeHatches.Kind.FLUID_INPUT&&menu.kind!=MeHatches.Kind.FLUID_OUTPUT){if(menu.page==1)ModGuiStyle.slot(g,leftPos+slot.x,topPos+slot.y);}else ModGuiStyle.slot(g,leftPos+slot.x,topPos+slot.y);}
        int count=menu.kind==MeHatches.Kind.PATTERN?18:MeBuffer.TYPES;
        for(int i=0;i<count;i++){
            int x=leftPos+8+i%9*18,y=topPos+(menu.kind==MeHatches.Kind.PATTERN?27:25)+(menu.kind==MeHatches.Kind.PATTERN?i/9*24:i/9*18);
            if(menu.kind==MeHatches.Kind.PATTERN){ModGuiStyle.slot(g,x,y);continue;}
            boolean fluid=menu.kind.fluid();if(fluid)ModGuiStyle.fluidSlot(g,x,y);else ModGuiStyle.slot(g,x,y);
            var tag=menu.views[i];
            if(menu.page==0&&tag.contains("ghost")){
                var key=MeKey.load(tag.getCompound("ghost"),minecraft.level.registryAccess());
                if(key!=null){
                    if(key.isFluid())FluidTankScreen.drawFluid(g,key.fluid(),x+1,y+1,14,14,1,0.48F);
                    else SlotFilterClient.ghostItem(g,key.item(),x,y);
                    SlotFilterClient.outline(g,x,y,2,false);
                }
            }else if(menu.page==1&&fluid&&tag.contains("stored_key")&&tag.getLong("stored")>0){
                var key=MeKey.load(tag.getCompound("stored_key"),minecraft.level.registryAccess());if(key!=null&&key.isFluid()){var stored=key.fluid().copyWithAmount((int)Math.min(Integer.MAX_VALUE,tag.getLong("stored")));FluidTankScreen.drawFluid(g,stored,x+1,y+1,14,14,1);String amountText=stored.getAmount()>=1000?(stored.getAmount()/1000)+"B":Integer.toString(stored.getAmount());g.drawString(font,amountText,x+1,y+8,0xFFFFFFFF,true);}
            }
            if(!SlotFilterClient.readOnly() && i==menu.selected && menu.page==0)SlotFilterClient.outline(g,x,y,0,true);
        }
    }

    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawString(font,title,8,7,0xFF404040,false);
        g.drawString(font,text(menu.online?"online":"offline"),8,17,menu.online?0xFF23823A:0xFF8C3030,false);
        if(menu.kind==MeHatches.Kind.PATTERN)g.drawString(font,text("processing_only"),8,76,0xFF404040,false);
        else g.drawString(font,text(menu.page==0?"page_filters":"page_buffer"),8,88,0xFF404040,false);
        g.drawString(font,playerInventoryTitle,8,inventoryLabelY,0xFF404040,false);
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        if(absorb!=null){absorb.active=!menu.fixed&&!SlotFilterClient.readOnly();absorb.setTooltip(menu.fixed?Tooltip.create(text("fixed_outputs")):null);absorb.setMessage(Component.empty().append(text("absorb")).append(": ").append(text(menu.absorb?"on":"off")));}
        if(pageFilters!=null){pageFilters.active=menu.page!=0;pageBuffer.active=menu.page!=1;}
        super.render(g,mx,my,partial);
        int slot=menu.kind==MeHatches.Kind.PATTERN?patternHit(mx,my):menu.page==0?filterHit(mx,my):slotHit(mx,my);
        if(slot>=0){var tag=menu.views[slot];var lines=new ArrayList<Component>();lines.add(Component.translatable("gui.orionstech.me.slot",slot+1));if(tag.contains("ghost")){var key=MeKey.load(tag.getCompound("ghost"),minecraft.level.registryAccess());if(key!=null)lines.add(key.name());}if(tag.contains("stored_name"))lines.add(Component.literal(tag.getString("stored_name")));lines.add(Component.translatable("gui.orionstech.me.stored",tag.getLong("stored")));if(menu.kind.input()&&menu.kind!=MeHatches.Kind.PATTERN)lines.add(Component.translatable("gui.orionstech.me.target_amount",tag.getLong("target")));if(menu.kind==MeHatches.Kind.PATTERN)lines.add(Component.translatable("gui.orionstech.me.pending",tag.getLong("pending")));g.renderComponentTooltip(font,lines,mx,my);}else renderTooltip(g,mx,my);
    }

    private int slotHit(double x,double y){for(int i=0;i<MeBuffer.TYPES;i++){int sx=leftPos+8+i%9*18,sy=topPos+25+i/9*18;if(x>=sx&&x<sx+16&&y>=sy&&y<sy+16)return i;}return -1;}
}
