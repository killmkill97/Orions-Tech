package dev.oriontech.neoforge.compat.emi;

import com.google.gson.*;
import dev.emi.emi.api.*;
import dev.emi.emi.api.recipe.*;
import dev.emi.emi.api.stack.*;
import dev.emi.emi.api.stack.serializer.EmiIngredientSerializer;
import dev.emi.emi.api.widget.*;
import dev.oriontech.neoforge.client.ModGuiStyle;
import dev.spacedcore.client.AsteroidViewerData;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.space.AsteroidConfig;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;

/** Discovery weights and independent per-mining-roll probabilities are deliberately separate pages. */
public final class AsteroidEmi {
    static Component text(String key,Object... args) { return Component.translatable("emi.orionstech.asteroid."+key,args); }
    public static String percent(double value) {
        return String.format(Locale.ROOT,"%.2f",value).replaceAll("0+$","").replaceAll("\\.$","")+"%";
    }
    static String path(String id) { return HexFormat.of().formatHex(id.getBytes(StandardCharsets.UTF_8)); }
    static Component name(String id) {
        String key="screen.orionstech.asteroid.type."+id;
        return I18n.exists(key)?Component.translatable(key):Component.literal(id);
    }
    public static void initialize(EmiInitRegistry r) { r.addIngredientSerializer(TypeStack.class,new EmiIngredientSerializer<TypeStack>() {
        public String getType() { return "orionstech_asteroid"; }
        public JsonElement serialize(TypeStack stack) { var json=new JsonObject();json.addProperty("type",getType());json.addProperty("id",stack.id);return json; }
        public EmiIngredient deserialize(JsonElement json) { return new TypeStack(json.getAsJsonObject().get("id").getAsString()); }
    }); }
    public static void register(EmiRegistry r) {
        var types=AsteroidViewerData.types(); if(types.isEmpty())return;
        var discover=new EmiRecipeCategory(ResourceLocation.parse("orionstech:asteroid_discovery"),EmiStack.of(NFContent.OBSERVATORY.get()));
        var mining=new EmiRecipeCategory(ResourceLocation.parse("orionstech:asteroid_mining"),EmiStack.of(NFContent.INTERSTELLAR_MINING_DRILL.get()));
        r.addCategory(discover);r.addCategory(mining);
        r.addWorkstation(discover,EmiStack.of(NFContent.OBSERVATORY.get()));
        r.addWorkstation(mining,EmiStack.of(NFContent.INTERSTELLAR_MINING_DRILL.get()));
        r.addWorkstation(mining,EmiStack.of(NFContent.ROCKET_ASSEMBLER.get()));
        long total=types.stream().mapToLong(AsteroidConfig.Type::weight).sum();
        r.addRecipe(new Discovery(discover,types,total));
        for(var type:types) { r.addEmiStack(new TypeStack(type.id()));r.addRecipe(new Mining(mining,type,total)); }
    }
    public static final class TypeStack extends EmiStack {
        private record Key(String id) {}
        final String id;
        TypeStack(String id) { this.id=id; }
        @Override public EmiStack copy() { return new TypeStack(id).setAmount(amount).setChance(chance); }
        @Override public boolean isEmpty() { return false; }
        @Override public DataComponentPatch getComponentChanges() { return DataComponentPatch.EMPTY; }
        @Override public Object getKey() { return new Key(id); }
        @Override public ResourceLocation getId() { return ResourceLocation.parse("orionstech:asteroid/"+path(id)); }
        @Override public Component getName() { return name(id); }
        @Override public List<Component> getTooltipText() { return List.of(getName()); }
        @Override public void render(GuiGraphics g,int x,int y,float delta,int flags) {
            var icon=switch(id) { case "M"->Items.RAW_IRON_BLOCK;case "C"->Items.COAL_BLOCK;case "S"->Items.QUARTZ_BLOCK;case "R"->Items.RAW_GOLD_BLOCK;default->Items.END_STONE; };
            EmiStack.of(icon,amount).render(g,x,y,delta,flags);
        }
    }
    public static final class ChanceSlot extends SlotWidget {
        private final double percent;
        public ChanceSlot(EmiIngredient stack,int x,int y,double percent) { super(stack,x,y);this.percent=percent; }
        @Override public void drawBackground(GuiGraphics g,int x,int y,float delta) { var b=getBounds();ModGuiStyle.slot(g,b.x()+1,b.y()+1); }
        @Override public void drawStack(GuiGraphics g,int x,int y,float delta) { var b=getBounds();getStack().render(g,b.x()+1,b.y()+1,delta,EmiIngredient.RENDER_ICON); }
        @Override public void drawOverlay(GuiGraphics g,int x,int y,float delta) {
            super.drawOverlay(g,x,y,delta);var font=Minecraft.getInstance().font;var b=getBounds();String label=AsteroidEmi.percent(percent);
            float scale=Math.min(0.55F,15F/Math.max(1,font.width(label)));var pose=g.pose();pose.pushPose();
            pose.translate(b.x()+17-font.width(label)*scale,b.y()+17-font.lineHeight*scale,250);pose.scale(scale,scale,1);
            g.drawString(font,label,0,0,0xFFFFFFFF,false);pose.popPose();
            if(getStack().getAmount()>1) { pose.pushPose();pose.translate(b.x()+1,b.y()+1,250);pose.scale(0.55F,0.55F,1);g.drawString(font,Long.toString(getStack().getAmount()),0,0,0xFFFFFFFF,false);pose.popPose(); }
        }
    }
    public record Discovery(EmiRecipeCategory category,List<AsteroidConfig.Type> types,long total) implements EmiRecipe {
        @Override public EmiRecipeCategory getCategory(){return category;}
        @Override public ResourceLocation getId(){return ResourceLocation.parse("orionstech:/asteroids/discovery");}
        @Override public List<EmiIngredient> getInputs(){return List.of();}
        @Override public List<EmiStack> getOutputs(){return types.stream().map(t->new TypeStack(t.id()).setChance(total==0?0:(float)((double)t.weight()/total))).toList();}
        @Override public int getDisplayWidth(){return 176;}
        @Override public int getDisplayHeight(){return 50+20*((types.size()+7)/8);}
        @Override public boolean supportsRecipeTree(){return false;}
        @Override public void addWidgets(WidgetHolder w){
            w.addDrawable(0,0,176,getDisplayHeight(),(g,x,y,d)->ModGuiStyle.panel(g,0,0,176,getDisplayHeight()));
            w.addText(text("discovery"),8,7,0xFF404040,false);
            var outputs=getOutputs();for(int i=0;i<outputs.size();i++)w.add(new ChanceSlot(outputs.get(i),8+i%8*20,23+i/8*20,total==0?0:100D*types.get(i).weight()/total))
                    .recipeContext(this).appendTooltip(text("weight",types.get(i).weight(),total));
            w.addText(text("weighted"),8,getDisplayHeight()-15,0xFF404040,false);
        }
    }
    public record Mining(EmiRecipeCategory category,AsteroidConfig.Type asteroid,long total) implements EmiRecipe {
        @Override public EmiRecipeCategory getCategory(){return category;}
        @Override public ResourceLocation getId(){return ResourceLocation.parse("orionstech:/asteroids/mining/"+path(asteroid.id()));}
        @Override public List<EmiIngredient> getInputs(){return List.of(new TypeStack(asteroid.id()));}
        @Override public List<EmiStack> getOutputs(){return asteroid.drops().stream().map(d->EmiStack.of(d.material(),d.count()).setChance((float)(d.chance()/100))).toList();}
        @Override public int getDisplayWidth(){return 176;}
        @Override public int getDisplayHeight(){return 64+20*((asteroid.drops().size()+7)/8);}
        @Override public boolean supportsRecipeTree(){return false;}
        @Override public void addWidgets(WidgetHolder w){
            w.addDrawable(0,0,176,getDisplayHeight(),(g,x,y,d)->ModGuiStyle.panel(g,0,0,176,getDisplayHeight()));
            w.add(new ChanceSlot(getInputs().getFirst(),8,8,total==0?0:100D*asteroid.weight()/total)).appendTooltip(text("weight",asteroid.weight(),total));
            w.addText(name(asteroid.id()),30,8,0xFF404040,false);
            w.addText(text("weight",asteroid.weight(),total),30,21,0xFF404040,false);
            var outputs=getOutputs();for(int i=0;i<outputs.size();i++)w.add(new ChanceSlot(outputs.get(i),8+i%8*20,40+i/8*20,asteroid.drops().get(i).chance())).recipeContext(this);
            w.addText(text("independent"),8,getDisplayHeight()-16,0xFF404040,false);
        }
    }
    private AsteroidEmi() {}
}
