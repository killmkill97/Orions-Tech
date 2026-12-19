package dev.oriontech.neoforge.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import dev.oriontech.neoforge.client.ModGuiStyle;
import dev.oriontech.neoforge.compat.emi.RecipeTierWidget.Tier;
import dev.oriontech.neoforge.generator.GeneratorBlock;
import dev.oriontech.neoforge.generator.GeneratorRecipe;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.registry.ModGenerators;
import java.math.BigDecimal;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;

/** 발전기 종류별 카테고리 하나, 연료 레시피별 페이지 하나를 등록한다. */
record GeneratorEmi(EmiRecipeCategory category, RecipeHolder<GeneratorRecipe> holder,
                    List<PowerTier> tiers) implements EmiRecipe {
    static void register(EmiRegistry registry) {
        var groups=new TreeMap<ResourceLocation,EnumMap<PowerTier,GeneratorBlock>>();
        for(var block:ModGenerators.ENTITY.get().getValidBlocks()){
            if(block instanceof GeneratorBlock generator)
                groups.computeIfAbsent(generator.kind(),k->new EnumMap<>(PowerTier.class)).put(generator.tier(),generator);
        }
        var recipes=registry.getRecipeManager().getAllRecipesFor(ModGenerators.RECIPE_TYPE.get());
        groups.forEach((kind,machines)->{
            var category=new EmiRecipeCategory(kind,EmiStack.of(machines.values().iterator().next()));
            registry.addCategory(category);
            for(var block:machines.values()) registry.addWorkstation(category,EmiStack.of(block));
            for(var holder:recipes){
                var recipe=holder.value();
                if(!recipe.generator().equals(kind)) continue;
                var tiers=machines.keySet().stream().filter(t->recipe.outputLimit(t)>=recipe.energy()).toList();
                if(!tiers.isEmpty()) registry.addRecipe(new GeneratorEmi(category,holder,tiers));
            }
        });
    }

    @Override public EmiRecipeCategory getCategory(){return category;}
    @Override public ResourceLocation getId(){
        // 기존 최소 티어의 EMI 즐겨찾기를 유지한다.
        var first=tiers.getFirst().label().toLowerCase(Locale.ROOT);
        return ResourceLocation.fromNamespaceAndPath("orionstech",
                "/generator/"+first+"/"+holder.id().getNamespace()+"/"+holder.id().getPath());
    }
    @Override public List<EmiIngredient> getInputs(){return List.of(EmiStack.of(holder.value().fluid(),holder.value().fluidAmount()));}
    @Override public List<EmiStack> getOutputs(){return List.of();}
    @Override public int getDisplayWidth(){return 176;}
    @Override public int getDisplayHeight(){return 96;}

    @Override public void addWidgets(WidgetHolder widgets){
        var recipe=holder.value();
        boolean timed=recipe.durationTicks()>1;
        var rates=new EnumMap<Tier,Component>(Tier.class);
        var parallels=new EnumMap<Tier,Component>(Tier.class);
        var consumption=new EnumMap<Tier,Component>(Tier.class);
        for(var tier:tiers){
            var key=Tier.valueOf(tier.label());
            long max=recipe.outputLimit(tier)/recipe.energy();
            long power=max*recipe.energy(), fluid=max*recipe.fluidAmount();
            var amps=BigDecimal.valueOf((double)power/tier.voltage()).stripTrailingZeros().toPlainString();
            rates.put(key,Component.literal(power+" FE/t · "+amps+" A"));
            parallels.put(key,timed?text("peak",max,power):text("parallel",max));
            consumption.put(key,timed?text("peak_average",decimal(fluid/(double)recipe.durationTicks()))
                    :text("maximum",fluid,power));
        }
        var selector=new RecipeTierWidget(140,9,rates);
        widgets.addDrawable(0,0,176,96,(g,x,y,delta)->{
            ModGuiStyle.panel(g,0,0,176,96);
            var font=Minecraft.getInstance().font;
            g.drawString(font,parallels.get(selector.selectedTier()),8,47,0xff404040,false);
            g.drawString(font,consumption.get(selector.selectedTier()),8,62,0xff404040,false);
        });
        widgets.add(new RecipeSlotWidget(getInputs().getFirst(),8,8,true));
        widgets.addText(timed?text("timed",recipe.fluidAmount(),decimal(recipe.durationTicks()/20.0))
                :recipe.fluid().getFluidType().getDescription(),31,13,0xff404040,false);
        widgets.addText(timed?text("per_batch",recipe.energy(),(long)recipe.energy()*recipe.durationTicks())
                :text("unit",recipe.fluidAmount(),recipe.energy()),8,32,0xff404040,false);
        widgets.addText(text(timed?"timed_pause":"dynamic"),8,78,0xff404040,false);
        widgets.add(selector);
    }

    private static String decimal(double n){return String.format(Locale.ROOT,"%.2f",n);}
    private static Component text(String key,Object... args){
        return Component.translatable("emi.orionstech.generator."+key,args);
    }
}
