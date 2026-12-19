package dev.oriontech.neoforge.compat.emi;

import com.mojang.math.Axis;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import dev.oriontech.neoforge.client.ModGuiStyle;
import dev.oriontech.neoforge.multiblock.StructureSync.Plan;
import dev.oriontech.neoforge.registry.ModPrecisionLaserEngraver;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.RenderTypeHelper;

import static dev.oriontech.neoforge.compat.emi.StructureEmi.*;

final class StructureWidget extends Widget implements StructureInput.View {
    private static final int X=4,Y=24;
    private final int wView,hView;
    private final Bounds panel, layers, parts, reset, options, grades;
    private record Cell(BlockPos pos,BlockState state,ModelData data) {}
    private final StructureEmi recipe;
    private final StructureSelection selection;
    private final boolean preview;
    private final Bounds bookmark=new Bounds(104,4,16,16);
    private final Map<RenderType,List<Cell>> passes=new IdentityHashMap<>();
    private final RandomSource random=RandomSource.create();
    private StructureView view;
    private final Map<Block,Integer> materials=new LinkedHashMap<>();
    private int variant, tier, layer=-1;
    private float pitch,yaw,scale,panX,panY;
    private String dimensions;

    StructureWidget(StructureEmi recipe,int height){
        this(recipe,height,false,0,0);
    }

    StructureWidget(StructureEmi recipe,int height,boolean preview,int variant,int tier){
        this.recipe=recipe;
        this.preview=preview;
        this.variant=variant;
        this.tier=tier;
        panel=new Bounds(0,0,WIDTH,height);
        // 작은 해상도에서는 조작부를 오른쪽으로 옮겨 검색창과 겹치지 않게 한다.
        boolean compact=height<134;
        wView=preview?86:compact?96:WIDTH-8;
        hView=height-Y-(compact||preview?4:40);
        selection=new StructureSelection(wView,hView);
        int x=compact?103:4;
        int row=compact?Y:height-38;
        layers=new Bounds(x,row,compact?69:86,16);
        parts=new Bounds(compact?103:92,compact?height-20:row,compact?32:43,16);
        reset=new Bounds(137,compact?height-20:row,35,16);
        options=new Bounds(x,row+18,compact?69:tiers()?80:168,16);
        grades=new Bounds(compact?x:variants()?86:4,row+(compact && variants()?36:18),compact?69:variants()?86:168,16);
        reset();
        update();
    }

    @Override public Bounds getBounds(){return panel;}
    private Plan plan(){return recipe.plans().get(variant);}
    private boolean engraver(){return ModPrecisionLaserEngraver.ID.equals(plan().id());}
    private boolean variants(){return recipe.plans().size()>1;}
    private boolean tiers(){return recipe.tiers().size()>1;}
    private void reset(){pitch=24; yaw=150; scale=1; panX=panY=0;}

    private void update(){
        selection.clear();
        passes.clear();
        materials.clear();
        var plan=plan();
        var size=plan.size();
        int width=size.getX(), height=size.getY(), depth=size.getZ();
        dimensions=width+"×"+height+"×"+depth;
        if(layer>=height) layer=height-1;
        var renderer=Minecraft.getInstance().getBlockRenderer();
        view=new StructureView(plan,layer,tiers()?recipe.tiers().getFirst():null,tiers()?recipe.tiers().get(tier):null);
        int bottom=layer<0?0:layer, top=layer<0?height:layer+1;
        for(int y=bottom;y<top;y++) for(int z=0;z<depth;z++) for(int x=0;x<width;x++){
            var state=view.actual(x,y,z);
            if(state.isAir()) continue;
            var pos=new BlockPos(x,y,z);
            var model=renderer.getBlockModel(state);
            var data=model.getModelData(view,pos,state,ModelData.EMPTY);
            var cell=new Cell(pos,state,data);
            random.setSeed(state.getSeed(pos));
            for(var pass:model.getRenderTypes(state,random,data))
                passes.computeIfAbsent(pass,k->new ArrayList<>()).add(cell);
            materials.merge(state.getBlock(),1,Integer::sum);
        }
    }

    @Override public void drag(int button,double dx,double dy){
        if(button==0){
            yaw=Mth.wrapDegrees(yaw+(float)dx);
            pitch=Mth.clamp(pitch+(float)dy,-90,90);
        } else {
            panX+=(float)dx;
            panY+=(float)dy;
        }
    }

    @Override public void click(int button,double x,double y){
        selection.click(plan(),view,button,x,y);
    }

    @Override public void scroll(double steps,double x,double y){
        if(selection.scroll(steps,x,y))return;
        float next=Mth.clamp(scale*(float)Math.pow(1.16,steps),0.35f,5);
        panX+=(x-(wView+selection.width())/2f-panX)*(1-next/scale);
        panY+=(y-hView/2f-panY)*(1-next/scale);
        scale=next;
    }

    private void drawModel(GuiGraphics g){
        var mc=Minecraft.getInstance();
        var pose=g.pose();
        var matrix=pose.last().pose();
        int left=Math.round(matrix.m30())+X, top=Math.round(matrix.m31())+Y;
        float originX=matrix.m30()+X, originY=matrix.m31()+Y, originZ=matrix.m32()+160;
        if(!preview && mc.screen instanceof dev.emi.emi.screen.RecipeScreen)
            StructureInput.show(mc.screen,this,left,top,wView,hView);
        var size=plan().size();
        float w=size.getX(), h=layer<0?size.getY():1, d=size.getZ();
        float diagonal=Mth.sqrt(w*w+d*d);
        int sidebar=selection.width();
        float units=scale*Math.min((wView-sidebar-8)/diagonal,(hView-8)/(h*0.92f+diagonal*0.41f));
        g.flush();
        g.enableScissor(left+sidebar,top,left+wView,top+hView);
        pose.pushPose();
        try {
            pose.translate(X+(wView+sidebar)/2f+panX,Y+hView/2f+panY,160);
            pose.scale(units,-units,units);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            pose.translate(-w/2,layer<0?-h/2:-layer-0.5f,-d/2);
            if(!preview)selection.transform(pose.last().pose(),originX,originY,originZ,diagonal+h);
            var renderer=mc.getBlockRenderer();
            // 월드와 같은 순서로 불투명 블록부터 그리고 유리 사이의 내부 면을 제외한다.
            for(var pass:RenderType.chunkBufferLayers()){
                var cells=passes.get(pass);
                if(cells==null) continue;
                var vertices=g.bufferSource().getBuffer(RenderTypeHelper.getEntityRenderType(pass,false));
                for(var cell:cells){
                    pose.pushPose();
                    try {
                        pose.translate(cell.pos.getX(),cell.pos.getY(),cell.pos.getZ());
                        renderer.renderBatched(cell.state,cell.pos,view,pose,vertices,true,random,cell.data,pass);
                    } finally {pose.popPose();}
                }
            }
            g.flush();
            var hit=selection.selected();
            if(hit!=null){
                float x=hit.getX(),y=hit.getY(),z=hit.getZ();
                LevelRenderer.addChainedFilledBoxVertices(pose,g.bufferSource().getBuffer(RenderType.debugFilledBox()),
                        x-.007,y-.007,z-.007,x+1.007,y+1.007,z+1.007,1f,.035f,.035f,.54f);
                g.flush();
            }
        } finally {
            pose.popPose();
            g.disableScissor();
        }
    }

    @Override public void render(GuiGraphics g,int mx,int my,float delta){
        ModGuiStyle.panel(g,0,0,WIDTH,panel.height());
        var font=Minecraft.getInstance().font;
        int right=WIDTH-5-font.width(dimensions);
        var title=plan().controller().getHoverName();
        g.drawString(font,font.plainSubstrByWidth(title.getString(),(preview?right:bookmark.x())-28),25,8,0xff292929,false);
        if(!preview) {
            boolean saved=recipe.bookmarked();
            g.fill(104,4,120,20,bookmark.contains(mx,my)?0xff43627a:0xff26323e);
            center(g,104,4,16,Component.literal(saved?"★":"☆"),saved?0xffffd450:0xffe3edf7);
        }
        g.drawString(font,dimensions,right,8,0xff454545,false);
        g.fill(X-1,Y-1,X+wView+1,Y+hView+1,0xff383838);
        g.fillGradient(X,Y,X+wView,Y+hView,0xff111720,0xff243446);
        g.drawManaged(()->{
            for(int x=X+8;x<X+wView;x+=12) for(int y=Y+7;y<Y+hView;y+=12)
                g.fill(x,y,x+1,y+1,0xff364657);
        });
        drawModel(g);
        if(preview){
            drawMaterials(g);
            return;
        }
        selection.render(g,X,Y,mx,my);
        selector(g,layers,layer<0?text("all"):text("layer",layer+1,plan().size().getY()),mx,my);
        button(g,parts.x(),parts.y(),parts.width(),text("parts"),mx,my);
        button(g,reset.x(),reset.y(),reset.width(),text("reset"),mx,my);
        if(variants()) selector(g,options,variantLabel(),mx,my);
        if(tiers()){
            var block=recipe.tiers().get(tier);
            var label=block instanceof dev.oriontech.neoforge.substation.block.SubstationBatteryBlock battery
                    ? text("battery",battery.tier().label()) : block.getName();
            selector(g,grades,label,mx,my);
        }
        if(!variants() && !tiers()){
            if(engraver())
                center(g,options.x(),options.y(),options.width(),text(options.width()>100?"emitter_down":"emitter_down_short"),0xff393939);
            else if(options.width()>100)
                center(g,options.x(),options.y(),options.width(),text("help"),0xff393939);
        }
    }

    private Component variantLabel(){
        String name=plan().variant();
        if(name.startsWith("height_")) return text("height",plan().size().getY());
        if(name.startsWith("size_")) return Component.literal(dimensions);
        return switch(name){
            case "main","left","right","top","bottom" -> text("coil."+name);
            default -> Component.literal(name);
        };
    }

    private void drawMaterials(GuiGraphics g){
        var font=Minecraft.getInstance().font;
        int columns=4, rows=Math.max(1,Math.ceilDiv(materials.size(),columns));
        float scale=Math.min(1f,hView/(rows*19f));
        g.pose().pushPose();
        g.pose().translate(94,Y,0);
        g.pose().scale(scale,scale,1);
        int i=0;
        for(var entry:materials.entrySet()){
            int x=(i%columns)*20, y=(i/columns)*19;
            var stack=entry.getKey().asItem().getDefaultInstance();
            ModGuiStyle.slot(g,x+1,y+1);
            g.renderItem(stack,x+1,y+1);
            var count=String.valueOf(entry.getValue());
            float fit=Math.min(1f,18f/font.width(count));
            g.pose().pushPose();
            g.pose().translate(x+18-font.width(count)*fit,y+18-8*fit,210);
            g.pose().scale(fit,fit,1);
            g.drawString(font,count,0,0,0xffffffff,true);
            g.pose().popPose();
            i++;
        }
        g.pose().popPose();
    }

    static net.minecraft.network.chat.MutableComponent text(String key,Object... args){
        return Component.translatable("emi.orionstech.structure."+key,args);
    }

    static void center(GuiGraphics g,int x,int y,int width,Component value,int color){
        var font=Minecraft.getInstance().font;
        float fit=Math.min(1,(width-2f)/Math.max(1,font.width(value)));
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x+(width-fit*font.width(value))/2,y+8-4*fit,0);
        pose.scale(fit,fit,1);
        g.drawString(font,value,0,0,color,false);
        pose.popPose();
    }

    private static void button(GuiGraphics g,int x,int y,int width,Component label,int mx,int my){
        boolean hover=mx>=x && mx<x+width && my>=y && my<y+16;
        g.fill(x,y,x+width,y+16,hover?0xff6cbfff:0xff444444);
        g.fill(x+1,y+1,x+width-1,y+15,hover?0xff305277:0xff26323e);
        center(g,x,y,width,label,0xffedf5ff);
    }

    private static void selector(GuiGraphics g,Bounds area,Component label,int mx,int my){
        int x=area.x(),y=area.y(),width=area.width(),arrow=width<80?10:14;
        g.fill(x,y,x+width,y+16,0xff15202a);
        button(g,x,y,arrow,Component.literal("<"),mx,my);
        button(g,x+width-arrow,y,arrow,Component.literal(">"),mx,my);
        center(g,x+arrow,y,width-2*arrow,label,0xffa6dcff);
    }

    private static int step(Bounds area,int x,int button){
        return x<area.x()+(area.width()<80?10:14) || button==1?-1:1;
    }

    @Override public boolean mouseClicked(int x,int y,int button){
        if(preview||button>1) return false;
        if(bookmark.contains(x,y)){recipe.toggleBookmark(variant,tier);return true;}
        if(reset.contains(x,y)){reset();selection.clear();return true;}
        if(layers.contains(x,y))
            layer=Math.floorMod(layer+1+step(layers,x,button),plan().size().getY()+1)-1;
        else if(variants() && options.contains(x,y))
            variant=Math.floorMod(variant+step(options,x,button),recipe.plans().size());
        else if(tiers() && grades.contains(x,y))
            tier=Math.floorMod(tier+step(grades,x,button),recipe.tiers().size());
        else return false;
        update();
        return true;
    }

    static ClientTooltipComponent line(Component value){
        return ClientTooltipComponent.create(value.getVisualOrderText());
    }

    @Override public List<ClientTooltipComponent> getTooltip(int x,int y){
        if(preview)return List.of();
        if(bookmark.contains(x,y))return List.of(line(text(recipe.bookmarked()?"unbookmark":"bookmark")));
        if(x>=X && x<X+wView && y>=Y && y<Y+hView)return selection.tooltip(x-X,y-Y);
        if(parts.contains(x,y)){
            var tip=new ArrayList<ClientTooltipComponent>();
            tip.add(line(text("example").withColor(0x92d6ff)));
            materials.forEach((block,count)->tip.add(line(Component.literal(count+" × ").append(block.getName()))));
            if(engraver()) tip.add(line(text("emitter_down").withColor(0xffcc66)));
            return tip;
        }
        if(engraver() && options.contains(x,y)) return List.of(line(text("emitter_down")),line(text("help")));
        if(tiers() && grades.contains(x,y))
            return List.of(line(recipe.tiers().get(tier).getName()));
        if(reset.contains(x,y)) return List.of(line(text("help")));
        if(y<Y && x>=24) return List.of(line(plan().controller().getHoverName()),line(text("help")));
        return List.of();
    }
}
