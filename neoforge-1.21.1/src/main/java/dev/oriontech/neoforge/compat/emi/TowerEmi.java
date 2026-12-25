package dev.oriontech.neoforge.compat.emi;
import dev.emi.emi.api.*;
import dev.emi.emi.api.recipe.*;
import dev.emi.emi.api.stack.*;
import dev.emi.emi.api.widget.WidgetHolder;
import dev.kmutliblock.recipe.MultiblockRecipe;
import dev.oriontech.neoforge.distillation.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import java.util.*;
public final class TowerEmi {
 public static void register(EmiRegistry registry){
  var icon=EmiStack.of(dev.oriontech.neoforge.registry.ModTower.ITEM.get());var cat=new EmiRecipeCategory(TowerRuntime.ID,icon);registry.addCategory(cat);registry.addWorkstation(cat,icon);
  var seen=new HashSet<String>();for(var r:TowerSync.CLIENT){String key=r.fluidInputs().toString()+r.fluidOutputs()+r.energyPerTick()+r.durationTicks();if(seen.add(key))registry.addRecipe(new Display(cat,r));}
 }
 private record Display(EmiRecipeCategory category,MultiblockRecipe recipe) implements EmiRecipe {
  public EmiRecipeCategory getCategory(){return category;}public ResourceLocation getId(){return recipe.id().withPrefix("/distillation/");}
  public List<EmiIngredient> getInputs(){return recipe.fluidInputs().stream().map(i->(EmiIngredient)EmiStack.of(BuiltInRegistries.FLUID.get(i.fluidId()),i.amountMb())).toList();}
  public List<EmiStack> getOutputs(){return recipe.fluidOutputs().stream().map(o->EmiStack.of(BuiltInRegistries.FLUID.get(o.fluidId()),o.amountMb())).toList();}
  public int getDisplayWidth(){return 176;}public int getDisplayHeight(){return Math.max(178,8+24*recipe.fluidOutputs().size()+60);}
  public void addWidgets(WidgetHolder w){
   w.addDrawable(0,0,176,getDisplayHeight(),(g,x,y,d)->dev.oriontech.neoforge.client.ModGuiStyle.panel(g,0,0,176,getDisplayHeight()));
   var inputs=getInputs();for(int i=0;i<inputs.size();i++)w.add(new RecipeSlotWidget(inputs.get(i),8+i*20,8,true));
   var outputs=getOutputs();for(int i=0;i<outputs.size();i++){w.add(new RecipeSlotWidget(outputs.get(i),100,8+i*24,true)).recipeContext(this);w.addText(Component.translatable("screen.orionstech.tower.floor_number",i+1),122,13+i*24,0xFF404040,false);}
   var usages=new EnumMap<RecipeTierWidget.Tier,RecipeEnergyWidget.Usage>(RecipeTierWidget.Tier.class);
   if(TowerRuntime.modeDependent(recipe)){
    var mode=TowerRuntime.fractionation(recipe)
            ?Component.translatable("screen.orionstech.tower.fractionation_tier",dev.oriontech.neoforge.machine.PowerTier.forRecipePower(recipe.energyPerTick()).label())
            :Component.translatable("screen.orionstech.tower.gas_basic");
    w.addText(mode,8,getDisplayHeight()-12,0xFF404040,false);
   }
   for(var t:dev.oriontech.neoforge.machine.PowerTier.values())if(t.ordinal()>=dev.oriontech.neoforge.machine.PowerTier.forRecipePower(recipe.energyPerTick()).ordinal()){int speed=dev.oriontech.neoforge.ebf.EbfRuntime.speed(recipe,t.ordinal());usages.put(RecipeTierWidget.Tier.valueOf(t.label()),new RecipeEnergyWidget.Usage(dev.oriontech.neoforge.ebf.EbfRuntime.power(recipe,t.ordinal()),(recipe.durationTicks()+speed-1)/speed));}
   w.add(new RecipeEnergyWidget(Math.max(110,8+24*outputs.size()),usages));
  }
 }
}
