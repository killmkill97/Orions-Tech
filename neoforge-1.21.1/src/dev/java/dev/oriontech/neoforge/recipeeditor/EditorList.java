package dev.oriontech.neoforge.recipeeditor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import java.util.*;
import java.util.function.Consumer;

/** Only visible entries are painted; rows and tiles share the same wheel and draggable thumb. */
final class EditorList extends AbstractWidget {
    record Row(String id,String label,List<EditorIcon> icons,String hint) {}
    private final List<Row> all;
    private List<Row> rows;
    private final Consumer<Row> select;
    private final boolean tiles;
    private int scroll,dragOffset;
    private boolean dragging;
    EditorList(int x,int y,int width,int height,List<Row> all,boolean tiles,String query,Consumer<Row> select){
        super(x,y,width,height,Component.literal("목록"));this.all=all;this.tiles=tiles;this.select=select;filter(query);
    }
    void filter(String query){
        var q=query.strip().toLowerCase(Locale.ROOT);
        rows=q.isEmpty()?all:all.stream().filter(r->r.label.toLowerCase(Locale.ROOT).contains(q)||r.id.contains(q)||r.hint.toLowerCase(Locale.ROOT).contains(q)).toList();
        scroll=0;
    }
    private int columns(){return tiles?3:1;}
    private int rowHeight(){return tiles?39:22;}
    private int cellWidth(){return (width-9)/columns();}
    private int content(){return ((rows.size()+columns()-1)/columns())*rowHeight();}
    private int max(){return Math.max(0,content()-height);}
    private int thumb(){return Math.min(height,Math.max(12,height*height/Math.max(height,content())));}
    private int barY(){return getY()+(max()==0?0:(int)((long)scroll*(height-thumb())/max()));}
    private void move(double y){scroll=Math.clamp((int)Math.round((y-getY()-dragOffset)*max()/Math.max(1,height-thumb())),0,max());}
    private Row at(double x,double y){
        if(!isMouseOver(x,y)||x>=getX()+cellWidth()*columns())return null;
        int index=((int)(y-getY())+scroll)/rowHeight()*columns()+(int)(x-getX())/cellWidth();
        return index<rows.size()?rows.get(index):null;
    }
    @Override public void onClick(double x,double y){
        if(x>=getX()+width-8){dragging=true;dragOffset=y>=barY()&&y<barY()+thumb()?(int)y-barY():thumb()/2;move(y);}
        else {var row=at(x,y);if(row!=null)select.accept(row);}
    }
    @Override protected void onDrag(double x,double y,double dx,double dy){if(dragging)move(y);}
    @Override public void onRelease(double x,double y){dragging=false;}
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){
        scroll=Math.clamp(scroll-(int)Math.round(dy*rowHeight()),0,max());return true;
    }
    private Row hovered;
    @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial){
        var font=Minecraft.getInstance().font;var over=at(mx,my);
        g.fill(getX(),getY(),getRight(),getBottom(),0xff333333);
        g.enableScissor(getX(),getY(),getRight()-8,getBottom());
        if(rows.isEmpty())g.drawString(font,"선택할 항목이 없습니다.",getX()+6,getY()+7,0xffcccccc,false);
        int first=scroll/rowHeight()*columns();
        for(int i=first;i<rows.size();i++){
            int x=getX()+i%columns()*cellWidth(),y=getY()+i/columns()*rowHeight()-scroll;
            if(y>=getBottom())break;
            var r=rows.get(i);g.fill(x+1,y+1,x+cellWidth()-1,y+rowHeight()-1,r==over?0xff5c6875:0xff494949);
            int count=Math.min(r.icons.size(),tiles?Math.max(1,(cellWidth()-8)/20):Math.min(7,(cellWidth()-70)/20));
            int end=x+cellWidth()-4;
            for(int k=0;k<count;k++)r.icons.get(k).draw(g,end-18*(count-k),y+(tiles?18:3),true);
            int space=cellWidth()-8-(tiles?0:count*18);
            g.drawString(font,font.plainSubstrByWidth(r.label,space),x+4,y+(tiles?5:7),-1,false);
        }
        g.disableScissor();
        g.fill(getRight()-7,getY(),getRight(),getBottom(),0xff222222);
        g.fill(getRight()-6,barY(),getRight()-1,barY()+thumb(),0xffaaaaaa);
        if(over!=hovered){hovered=over;setTooltip(over==null?null:Tooltip.create(Component.literal(over.hint)));}
    }
    @Override protected void updateWidgetNarration(NarrationElementOutput output){defaultButtonNarrationText(output);}
}
