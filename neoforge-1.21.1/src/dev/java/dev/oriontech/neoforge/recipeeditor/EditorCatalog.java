package dev.oriontech.neoforge.recipeeditor;

import com.google.gson.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import java.io.IOException;
import java.util.*;

final class EditorCatalog {
    static List<EditorList.Row> picks(boolean liquid,boolean tags){
        List<EditorList.Row> rows=new ArrayList<>();
        if(tags){
            var names=liquid?BuiltInRegistries.FLUID.getTagNames().map(t->t.location()):BuiltInRegistries.ITEM.getTagNames().map(t->t.location());
            names.sorted().forEach(id->{
                var obj=new JsonObject();obj.addProperty("tag",id.toString());
                rows.add(row(id,"#"+id,EditorIcon.read(obj,liquid)));
            });
        } else if(liquid){
            for(var fluid:BuiltInRegistries.FLUID){
                if(fluid==Fluids.EMPTY)continue;
                var id=BuiltInRegistries.FLUID.getKey(fluid);
                var stack=new FluidStack(fluid,1000);
                rows.add(row(id,stack.getHoverName().getString(),new EditorIcon(ItemStack.EMPTY,stack,1,false)));
            }
        } else {
            for(var item:BuiltInRegistries.ITEM){
                if(item==Items.AIR)continue;
                var stack=new ItemStack(item);
                rows.add(row(BuiltInRegistries.ITEM.getKey(item),stack.getHoverName().getString(),new EditorIcon(stack,FluidStack.EMPTY,1,false)));
            }
        }
        return rows;
    }
    private static EditorList.Row row(ResourceLocation id,String label,EditorIcon icon){
        return new EditorList.Row(id.toString(),label,List.of(icon),label+"\n"+id);
    }
    static List<EditorList.Row> recipes(RecipeSources store,String type)throws IOException{
        var rows=new ArrayList<EditorList.Row>();
        for(String id:store.list(type)){
            var draft=new RecipeDraft(type,JsonParser.parseString(store.load(id).source()).getAsJsonObject());
            var icons=new ArrayList<EditorIcon>();var hint=new StringBuilder(id);
            for(int i=0;i<draft.cells.length;i++){
                if(!RecipeDraft.output(i)||draft.cells[i]==null)continue;
                var icon=EditorIcon.read(draft.cells[i],RecipeDraft.fluid(i));icons.add(icon);
                hint.append("\n").append(icon.fluid().isEmpty()?icon.item().getHoverName().getString():icon.fluid().getHoverName().getString())
                    .append(" × ").append(icon.amount()).append(RecipeDraft.fluid(i)?" mB":"");
            }
            rows.add(new EditorList.Row(id,id,icons,hint.toString()));
        }
        return rows;
    }
}
