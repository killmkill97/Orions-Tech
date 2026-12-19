package dev.oriontech.neoforge.recipeeditor;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import dev.oriontech.neoforge.client.FluidTankScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.fluids.FluidStack;

record EditorIcon(ItemStack item,FluidStack fluid,int amount,boolean tagged) {
    static EditorIcon read(JsonElement value,boolean liquid){
        if(value.isJsonArray() && !value.getAsJsonArray().isEmpty())return read(value.getAsJsonArray().get(0),liquid);
        if(value.isJsonObject()){
            var obj=value.getAsJsonObject();boolean tag=obj.has("tag");
            var key=obj.get(tag?"tag":liquid?"fluid":obj.has("id")?"id":"item");
            if(key!=null){
                var id=ResourceLocation.parse(key.getAsString());
                int count=obj.has("amount")?obj.get("amount").getAsInt():obj.has("count")?obj.get("count").getAsInt():1;
                if(liquid){
                    var type=tag?BuiltInRegistries.FLUID.getTag(TagKey.create(Registries.FLUID,id)).filter(t->t.size()>0).map(t->t.get(0).value()).orElse(net.minecraft.world.level.material.Fluids.EMPTY):BuiltInRegistries.FLUID.get(id);
                    return new EditorIcon(ItemStack.EMPTY,new FluidStack(type,count),count,tag);
                }
                var type=tag?BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM,id)).filter(t->t.size()>0).map(t->t.get(0).value()).orElse(Items.BARRIER):BuiltInRegistries.ITEM.get(id);
                var stack=new ItemStack(type);
                if(obj.has("components")&&obj.has("id")){
                    var ops=Minecraft.getInstance().level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
                    stack=ItemStack.CODEC.parse(ops,obj).result().orElse(stack);
                }
                return new EditorIcon(stack,FluidStack.EMPTY,count,tag);
            }
        }
        return new EditorIcon(new ItemStack(Items.BARRIER),FluidStack.EMPTY,1,false);
    }
    void draw(GuiGraphics g,int x,int y,boolean number){
        if(fluid.isEmpty())g.renderItem(item,x,y);else FluidTankScreen.drawFluid(g,fluid,x,y,16,16,1);
        g.pose().pushPose();g.pose().translate(0,0,250);
        if(number){
            String text=Integer.toString(amount);
            var font=Minecraft.getInstance().font;
            g.pose().pushPose();g.pose().translate(x+16,y+(tagged?7:16),0);g.pose().scale(.75f,.75f,1);
            g.drawString(font,text,-font.width(text),-8,0xffffffff,true);g.pose().popPose();
        }
        if(tagged)for(int d=0;d<5;d++){g.fill(x+11+d,y+11+d,x+12+d,y+12+d,-1);g.fill(x+15-d,y+11+d,x+16-d,y+12+d,-1);}
        g.pose().popPose();
    }
}
