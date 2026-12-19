package dev.oriontech.neoforge.recipeeditor;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.stack.EmiIngredient;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.ArrayList;

final class EditorEmiCatalog {
    static void addRecipes(RuntimeRecipeCatalog catalog) {
        int anonymous=0;
        for (var recipe : EmiApi.getRecipeManager().getRecipes()) {
            var location=recipe.getId();
            var category=recipe.getCategory().getId();
            String id=location==null ? category+"/anonymous/"+(++anonymous) : location.toString();
            if(catalog.contains(id))continue;
            if(location!=null && location.getPath().startsWith("/")) {
                String path=location.getPath().substring(1);
                if(catalog.contains(location.getNamespace()+":"+path))continue;
                if(category.equals(dev.oriontech.neoforge.distillation.TowerRuntime.ID) && path.startsWith("distillation/")
                        && catalog.contains(location.getNamespace()+":"+path.substring("distillation/".length())))continue;
                int data=path.indexOf("/data/");
                if(data>=0){
                    String key=path.substring(data+6).replaceFirst("/",":");
                    if(catalog.contains(key))continue;
                }
            }
            var outputs=new ArrayList<EditorIcon>();
            for(var output:recipe.getOutputs()){
                int n=(int)Math.clamp(output.getAmount(),1,Integer.MAX_VALUE);
                if(output.getKey() instanceof Fluid fluid)outputs.add(RuntimeRecipeCatalog.fluid(new FluidStack(fluid,n)));
                else if(!output.getItemStack().isEmpty())outputs.add(RuntimeRecipeCatalog.item(output.getItemStack().copyWithCount(n)));
            }
            catalog.add(id,category.getPath().replaceFirst("^(lv|mv|hv)_",""),"",outputs,()->{
                var b=new StringBuilder(recipe.getCategory().getName().getString());
                for(var i:recipe.getInputs()) append(b,"입력",i);
                for(var i:recipe.getCatalysts()) append(b,"촉매",i);
                for(var o:recipe.getOutputs()) append(b,"출력",o);
                return b.toString();
            });
        }
    }
    private static void append(StringBuilder b,String role,EmiIngredient ingredient) {
        if(ingredient.getEmiStacks().isEmpty())return;
        var stack=ingredient.getEmiStacks().getFirst();
        b.append("\n").append(role).append(" ").append(stack.getName().getString()).append(" × ").append(ingredient.getAmount());
        if(ingredient.getChance()<1)b.append(" (").append(ingredient.getChance()*100).append("%)");
    }
    private EditorEmiCatalog(){}
}
