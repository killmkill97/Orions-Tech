package dev.oriontech.neoforge.compat.emi;

import dev.emi.emi.api.*;
import dev.emi.emi.api.recipe.*;
import dev.emi.emi.api.stack.*;
import dev.emi.emi.api.widget.WidgetHolder;
import dev.oriontech.neoforge.largefurnace.LargeFurnaceRuntime;
import dev.oriontech.neoforge.client.ModGuiStyle;
import dev.oriontech.neoforge.registry.ModItems;
import dev.oriontech.neoforge.machine.MachineKind;
import dev.oriontech.neoforge.machine.ProcessingRecipe;
import dev.oriontech.neoforge.machine.ProcessingRecipes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.*;
import java.util.*;

public final class LargeFurnaceEmi {
    public static void register(EmiRegistry registry){
        var icon=EmiStack.of(ModItems.LARGE_FURNACE_CONTROLLER.get());var category=new EmiRecipeCategory(LargeFurnaceRuntime.ID,icon);
        registry.addCategory(category);registry.addWorkstation(category,icon);
        var level=net.minecraft.client.Minecraft.getInstance().level;if(level==null)return;
        for(var holder:registry.getRecipeManager().getAllRecipesFor(RecipeType.SMELTING)){
            if(holder.value() instanceof dev.oriontech.neoforge.recipe.OreCookingRecipes.Conditional ore && !ore.enabled(true))continue;
            var output=holder.value().getResultItem(level.registryAccess());if(output.isEmpty()||!visible(output))continue;
            var ingredients=Arrays.stream(holder.value().getIngredients().getFirst().getItems()).filter(LargeFurnaceRuntime::displayPermitted).filter(stack->dev.oriontech.neoforge.recipe.OreCookingRecipes.permitsOutput(stack,output,true)).filter(LargeFurnaceEmi::visible).map(EmiStack::of).map(s->(EmiIngredient)s).toList();
            if(!ingredients.isEmpty())registry.addRecipe(new Display(category,holder,EmiIngredient.of(ingredients),EmiStack.of(output.copy())));
        }
        for(var recipe:ProcessingRecipes.forMachine(MachineKind.ALLOY_SMELTER,registry.getRecipeManager(),true)){
            if(!recipe.fluidsIn().isEmpty()||!recipe.fluidsOut().isEmpty()||recipe.itemsIn().isEmpty()||recipe.itemsOut().size()!=1||!recipe.chanceOutputs().isEmpty()||!recipe.chanceFluids().isEmpty())continue;
            var output=recipe.itemsOut().getFirst();if(visible(output))registry.addRecipe(new AlloyDisplay(category,recipe));
        }
    }
    private static boolean visible(net.minecraft.world.item.ItemStack stack){var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());return !id.getNamespace().equals("gridengineering")||dev.oriontech.neoforge.OrionTechNeoForge.isAllowedGridItem(id.getPath());}
    private record Display(EmiRecipeCategory category,RecipeHolder<SmeltingRecipe> holder,EmiIngredient input,EmiStack output) implements EmiRecipe {
        @Override public EmiRecipeCategory getCategory(){return category;}
        @Override public ResourceLocation getId(){return ResourceLocation.fromNamespaceAndPath("orionstech","/large_furnace/"+holder.id().getNamespace()+"/"+holder.id().getPath());}
        @Override public List<EmiIngredient> getInputs(){return List.of(input);}
        @Override public List<EmiStack> getOutputs(){return List.of(output);}
        @Override public int getDisplayWidth(){return 176;}@Override public int getDisplayHeight(){return 116;}
        @Override public void addWidgets(WidgetHolder widgets){
            int ticks=LargeFurnaceRuntime.duration(holder.value().getCookingTime(),1);
            widgets.addDrawable(0,0,176,116,(g,mx,my,d)->ModGuiStyle.panel(g,0,0,176,116));
            widgets.addText(Component.translatable("emi.orionstech.large_furnace.basis"),8,8,0xFF404040,false);
            widgets.addSlot(input,32,28);widgets.addSlot(getOutputs().getFirst(),120,28).recipeContext(this);widgets.addFillingArrow(76,29,(int)Math.min(Integer.MAX_VALUE,ticks*50L));
            var usages=new EnumMap<RecipeTierWidget.Tier,RecipeEnergyWidget.Usage>(RecipeTierWidget.Tier.class);
            for(var tier:dev.oriontech.neoforge.machine.PowerTier.values())usages.put(RecipeTierWidget.Tier.valueOf(tier.label()),new RecipeEnergyWidget.Usage(2,ticks));
            widgets.add(new RecipeEnergyWidget(58,usages));
            widgets.addText(Component.translatable("emi.orionstech.large_furnace.parallel"),8,102,0xFF404040,false);
        }
    }
    private record AlloyDisplay(EmiRecipeCategory category,ProcessingRecipe recipe) implements EmiRecipe {
        @Override public EmiRecipeCategory getCategory(){return category;}
        @Override public ResourceLocation getId(){return ResourceLocation.fromNamespaceAndPath("orionstech","/large_furnace/alloy/"+recipe.id().replace(':','_').replace(' ','_'));}
        @Override public List<EmiIngredient> getInputs(){
            var result=new ArrayList<EmiIngredient>();
            for(var input:recipe.itemsIn()){
                var alternatives=new ArrayList<EmiIngredient>();
                for(var tag:input.tags())alternatives.add(EmiIngredient.of(tag));
                for(var item:input.options())alternatives.add(EmiStack.of(item));
                result.add(EmiIngredient.of(alternatives,input.count()));
            }
            return result;
        }
        @Override public List<EmiStack> getOutputs(){return List.of(EmiStack.of(recipe.itemsOut().getFirst()));}
        @Override public int getDisplayWidth(){return 176;}@Override public int getDisplayHeight(){return 116;}
        @Override public void addWidgets(WidgetHolder widgets){
            int ticks=LargeFurnaceRuntime.duration(recipe.duration(),1);
            widgets.addDrawable(0,0,176,116,(g,mx,my,d)->ModGuiStyle.panel(g,0,0,176,116));
            widgets.addText(Component.translatable("emi.orionstech.large_furnace.alloy_basis"),8,8,0xFF404040,false);
            var inputs=getInputs();for(int i=0;i<inputs.size();i++)widgets.addSlot(inputs.get(i),24+i*20,28);
            widgets.addSlot(getOutputs().getFirst(),120,28).recipeContext(this);widgets.addFillingArrow(76,29,(int)Math.min(Integer.MAX_VALUE,ticks*50L));
            var usages=new EnumMap<RecipeTierWidget.Tier,RecipeEnergyWidget.Usage>(RecipeTierWidget.Tier.class);
            long power=recipe.fePerTick();int duration=ticks;
            for(int tier=recipe.tier().ordinal();tier<dev.oriontech.neoforge.machine.PowerTier.values().length;tier++){
                usages.put(RecipeTierWidget.Tier.valueOf(dev.oriontech.neoforge.machine.PowerTier.values()[tier].label()),new RecipeEnergyWidget.Usage(power,duration));
                power=Math.multiplyExact(power,4);duration=Math.max(1,(duration+1)/2);
            }
            widgets.add(new RecipeEnergyWidget(58,usages));
            widgets.addText(Component.translatable("emi.orionstech.large_furnace.alloy_parallel"),8,102,0xFF404040,false);
        }
    }
    private LargeFurnaceEmi(){}
}
