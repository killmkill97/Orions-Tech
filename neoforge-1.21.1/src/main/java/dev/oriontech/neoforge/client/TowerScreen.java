package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.distillation.TowerMenu;
import dev.oriontech.neoforge.distillation.TowerRuntime;
import dev.oriontech.neoforge.distillation.TowerSync;
import dev.oriontech.neoforge.machine.PowerTier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** 공통 회색 패널 안의 검은 터미널. 저장 슬롯/그림은 없다. */
public final class TowerScreen extends VoltageMachineScreen<TowerMenu> {
    private net.minecraft.client.gui.components.Button gasMode;
    private java.util.List<dev.kmutliblock.recipe.MultiblockRecipe> syncedRecipes;
    private java.util.List<dev.kmutliblock.recipe.MultiblockRecipe> previews=java.util.List.of();
    private int previewMode=-1;
    @Override protected void init(){
        super.init();
        gasMode=addRenderableWidget(net.minecraft.client.gui.components.Button.builder(modeLabel(),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,TowerMenu.MODE_BUTTON))
                .bounds(leftPos+imageWidth-154,topPos+4,148,18).build());
    }
    private Component modeLabel(){return Component.translatable(menu.value(7)==1?"screen.orionstech.tower.fractionation":"screen.orionstech.tower.gas_basic");}
    @Override protected void containerTick(){super.containerTick();gasMode.setMessage(modeLabel());gasMode.active=menu.value(2)==0;}
    private static final int TEXT=MultiblockTerminal.TEXT;
    public TowerScreen(TowerMenu menu,Inventory inventory,Component title){super(menu,inventory,title);imageWidth=380;imageHeight=230;}
    @Override protected int headerReservedWidth() { return 158; }
    @Override protected int tier(){return Math.clamp(menu.value(3),0,PowerTier.values().length-1);}
    @Override protected int maximum(){return Math.clamp(menu.value(4),0,PowerTier.values().length-1);}
    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my){
        MultiblockTerminal.panel(g, leftPos, topPos, imageWidth, imageHeight);
        MultiblockTerminal.progress(g, leftPos + 16, topPos + imageHeight - 28, imageWidth - 32, menu.value(1), menu.value(2));
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        MultiblockTerminal.title(g, font, title);int y=36;
        g.drawString(font,Component.translatable("screen.orionstech.ebf.formation").append(Component.translatable(menu.value(0)>0?"screen.orionstech.ebf.formed":"screen.orionstech.ebf.unformed")),16,y,TEXT,false);y+=16;
        Component recipe=Component.translatable("screen.orionstech.ebf.none");
        if(menu.value(2)>0)recipe=Component.translatable(BuiltInRegistries.FLUID.byId(menu.value(6)&0xFFFF).getFluidType().getDescriptionId());
        g.drawString(font,Component.translatable("screen.orionstech.ebf.processing").append(recipe),16,y,TEXT,false);y+=16;
        int speed=Math.max(1,menu.value(12));int duration=(menu.value(2)+speed-1)/speed;int progress=menu.value(1)/speed;
        String progressSeconds=MultiblockTerminal.seconds(progress);
        String durationSeconds=MultiblockTerminal.seconds(duration);
        g.drawString(font,Component.translatable("screen.orionstech.ebf.progress",progressSeconds,durationSeconds),16,y,TEXT,false);y+=16;
        int status=Math.clamp(menu.value(5),0,7);g.drawString(font,Component.translatable("screen.orionstech.ebf.status."+status),16,y,TEXT,false);y+=16;
        long power=(menu.value(9)&0xFFFFL)|((menu.value(10)&0xFFFFL)<<16);
        g.drawString(font,Component.translatable("screen.orionstech.tower.floors",menu.outputFloors(),menu.structureHeight()),16,y,TEXT,false);y+=16;
        g.drawString(font,Component.translatable("screen.orionstech.tower.profile",menu.value(11),PowerTier.values()[tier()].label(),power),16,y,TEXT,false);
        if(menu.value(2)==0){
            if(syncedRecipes!=TowerSync.CLIENT||previewMode!=menu.value(7)){
                syncedRecipes=TowerSync.CLIENT;previewMode=menu.value(7);
                previews=TowerRuntime.FRACTIONATION_FEEDS.stream().flatMap(feed->syncedRecipes.stream()
                        .filter(r->TowerRuntime.fractionation(r)==(previewMode==1))
                        .filter(r->!r.fluidInputs().isEmpty()&&r.fluidInputs().getFirst().fluidId().equals(feed))
                        .findFirst().stream()).toList();
            }
            for(int column=0;column<previews.size();column++){
                var preview=previews.get(column);
                int x=16+column*(imageWidth-32)/previews.size();
                var feed=BuiltInRegistries.FLUID.get(preview.fluidInputs().getFirst().fluidId());
                g.drawString(font,Component.translatable("screen.orionstech.tower.preview",
                        Component.translatable(feed.getFluidType().getDescriptionId())),x,y+10,TEXT,false);
                for(int i=0;i<Math.min(6,preview.fluidOutputs().size());i++){
                    var fluid=BuiltInRegistries.FLUID.get(preview.fluidOutputs().get(i).fluidId());
                    var line=Component.translatable("screen.orionstech.tower.floor",i+1,Component.translatable(fluid.getFluidType().getDescriptionId()));
                    g.drawString(font,line,x,y+21+i*11,TEXT,false);
                }
            }
            return;
        }
        for(int i=0;i<menu.outputFloors();i++){
            int fluid=menu.outputFluid(i);if(fluid==0)break;
            var name=Component.translatable(BuiltInRegistries.FLUID.byId(fluid).getFluidType().getDescriptionId());
            drawFloor(g,i,y+14,name);
        }

    }
    private void drawFloor(GuiGraphics g,int index,int y,Component name){
        g.drawString(font,Component.translatable("screen.orionstech.tower.floor",index+1,name),16+(index/6)*180,y+(index%6)*11,TEXT,false);
    }
}






