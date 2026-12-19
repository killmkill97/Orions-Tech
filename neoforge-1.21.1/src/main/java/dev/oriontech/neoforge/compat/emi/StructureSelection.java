package dev.oriontech.neoforge.compat.emi;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.stack.EmiStack;
import dev.oriontech.neoforge.multiblock.StructureSync.Plan;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Coordinates are relative to the clipped preview, independent of recipe page and GUI scale. */
final class StructureSelection {
    private final Matrix4f inverse = new Matrix4f();
    private final int maxColumns, maxRows;
    private int columns, capacity;
    private float reach;
    private BlockPos selected;
    private List<List<Block>> groups = List.of();
    private int[] chosen;
    private int page, minimum;

    StructureSelection(int width,int height) {
        maxColumns=width<120?2:4;
        maxRows=Math.clamp((height-19)/18,2,4);
    }

    void transform(Matrix4f matrix, float left, float top, float depth, float radius) {
        inverse.set(matrix).translateLocal(-left,-top,-depth).invert();
        reach=radius;
    }

    BlockPos selected(){return selected;}

    void clear(){
        selected=null;
        groups=List.of();
        page=0;
    }

    private BlockPos pick(StructureView view,double x,double y) {
        var center=inverse.transformPosition(new Vector3f((float)x,(float)y,0));
        var vector=inverse.transformDirection(new Vector3f(0,0,1)).normalize(reach);
        var origin=new Vec3(center.x,center.y,center.z);
        var ray=new Vec3(vector.x,vector.y,vector.z);
        return BlockGetter.traverseBlocks(origin.add(ray),origin.subtract(ray),view,
                (v,pos)->v.getBlockState(pos).isAir()?null:pos.immutable(),v->null);
    }

    void click(Plan plan,StructureView view,int button,double x,double y){
        if(contains(x,y)){
            if(pages() && y>=height()-13) {
                page=Math.floorMod(page+(x<width()/2.0?-1:1),Math.ceilDiv(groups.size(),capacity));
            } else {
                int slot=slot(x,y);
                if(slot>=0) {
                    var stack=EmiStack.of(block(slot));
                    if(button==0) EmiApi.displayRecipes(stack);
                    else EmiApi.displayUses(stack);
                } else clear();
            }
            return;
        }
        if(button!=0) return;
        var hit=pick(view,x,y);
        if(hit==null || hit.equals(selected)){clear();return;}
        selected=hit;
        var rule=plan.choices(hit);
        var current=view.actual(hit.getX(),hit.getY(),hit.getZ()).getBlock();
        minimum=rule.minimum();
        groups=rule.groups().isEmpty()?List.of(List.of(current)):rule.groups();
        columns=Math.clamp(groups.size(),2,maxColumns);
        capacity=columns*maxRows;
        if(pages() && maxRows>2)capacity-=columns;
        chosen=new int[groups.size()];
        for(int i=0;i<groups.size();i++) chosen[i]=Math.max(0,groups.get(i).indexOf(current));
        page=0;
    }

    private int count(){return Math.min(capacity,groups.size()-page*capacity);}
    private boolean pages(){return groups.size()>capacity;}
    int width(){return selected==null?0:columns*18+8;}
    private int height(){return 19+18*Math.ceilDiv(count(),columns)+(pages()?13:0);}
    private boolean contains(double x,double y){
        return selected!=null && x>=2 && x<width()-1 && y>=2 && y<height();
    }
    private int slot(double x,double y){
        if(!contains(x,y) || x<4 || x>=width()-4 || y<17) return -1;
        int local=(int)(x-4)/18+columns*((int)(y-17)/18);
        return local<count()?page*capacity+local:-1;
    }
    private Block block(int index){return groups.get(index).get(chosen[index]);}

    boolean scroll(double delta,double x,double y){
        if(!contains(x,y))return false;
        int slot=slot(x,y);
        int step=delta>0?-1:1;
        if(slot>=0 && groups.get(slot).size()>1)
            chosen[slot]=Math.floorMod(chosen[slot]+step,groups.get(slot).size());
        else if(groups.size()>capacity)
            page=Math.floorMod(page+step,Math.ceilDiv(groups.size(),capacity));
        return true;
    }

    List<ClientTooltipComponent> tooltip(int x,int y){
        if(!contains(x,y))return List.of();
        int index=slot(x,y);
        var lines=new ArrayList<ClientTooltipComponent>();
        if(index>=0){
            lines.addAll(EmiStack.of(block(index)).getTooltip());
            int n=groups.get(index).size();
            if(n>1)lines.add(StructureWidget.line(StructureWidget.text("cycle",chosen[index]+1,n).withColor(0x95deff)));
            lines.add(StructureWidget.line(StructureWidget.text("open").withColor(0xbfcbd6)));
        }
        if(minimum>=0)lines.add(StructureWidget.line(StructureWidget.text("minimum",minimum).withColor(0xffcf72)));
        return lines;
    }

    void render(GuiGraphics g,int x,int y,int mx,int my){
        if(selected==null)return;
        g.pose().pushPose();
        g.pose().translate(x,y,370);
        g.fill(2,2,width()-1,height(),0xff59748a);
        g.fill(3,3,width()-2,height()-1,0xff111c28);
        var label=minimum>=0?StructureWidget.text("min_short",minimum):StructureWidget.text("allowed");
        StructureWidget.center(g,4,2,width()-8,label,minimum>=0?0xffffcf72:0xffbaddf4);
        if(pages()) StructureWidget.center(g,4,height()-15,width()-8,
                Component.literal("< "+(page+1)+"/"+Math.ceilDiv(groups.size(),capacity)+" >"),0xffeaf6ff);
        int hover=slot(mx-x,my-y);
        for(int i=0;i<count();i++){
            int index=page*capacity+i;
            int sx=4+(i%columns)*18, sy=17+(i/columns)*18;
            g.fill(sx,sy,sx+17,sy+17,index==hover?0xff6090ad:0xff293e52);
            g.renderItem(block(index).asItem().getDefaultInstance(),sx+1,sy+1);
            if(groups.get(index).size()>1)g.fill(sx+1,sy,sx+6,sy+2,0xff7ce9ff);
        }
        g.pose().popPose();
    }
}
