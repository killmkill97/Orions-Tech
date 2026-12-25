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
import dev.oriontech.neoforge.registry.ModLargeCombustionTurbine;
import dev.oriontech.neoforge.turbine.LargeCombustionTurbine;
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
        var combustion = new EmiRecipeCategory(ModLargeCombustionTurbine.ID, EmiStack.of(ModLargeCombustionTurbine.ITEM.get()));
        registry.addCategory(combustion);
        registry.addWorkstation(combustion, EmiStack.of(ModLargeCombustionTurbine.ITEM.get()));
        var turbine = new EmiRecipeCategory(dev.oriontech.neoforge.registry.ModLargeGasTurbine.ID,
                EmiStack.of(dev.oriontech.neoforge.registry.ModLargeGasTurbine.ITEM.get()));
        registry.addCategory(turbine);
        registry.addWorkstation(turbine, EmiStack.of(dev.oriontech.neoforge.registry.ModLargeGasTurbine.ITEM.get()));
        for (var mount : dev.oriontech.neoforge.registry.ModRotors.HOLDERS.values())
            registry.addWorkstation(turbine, EmiStack.of(mount.get()));
        for (var holder : recipes) {
            var recipe = holder.value();
            if (recipe.supportsLargeCombustionTurbine())
                registry.addRecipe(new GeneratorEmi(combustion, holder, List.of(PowerTier.EV)));
            if (!recipe.supportsLargeGasTurbine()) continue;
            var tiers = dev.oriontech.neoforge.registry.ModUpperTiers.TIERS.stream()
                    .filter(t -> t.voltage() >= recipe.minimumVoltage()).toList();
            if (!tiers.isEmpty()) registry.addRecipe(new GeneratorEmi(turbine, holder, tiers));
        }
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
        if (category.getId().equals(dev.oriontech.neoforge.registry.ModLargeGasTurbine.ID)
                || category.getId().equals(ModLargeCombustionTurbine.ID))
            return ResourceLocation.fromNamespaceAndPath("orionstech", "/" + category.getId().getPath() + "/"
                    + holder.id().getNamespace() + "/" + holder.id().getPath());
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
        if (category.getId().equals(ModLargeCombustionTurbine.ID)) {
            String key = "emi.orionstech.large_combustion_generator.";
            int lanes = LargeCombustionTurbine.BASE_LIMIT / recipe.energy();
            int base = lanes * recipe.energy();
            widgets.addDrawable(0, 0, 176, 96, (g, x, y, delta) -> ModGuiStyle.panel(g, 0, 0, 176, 96));
            widgets.add(new RecipeSlotWidget(getInputs().getFirst(), 8, 6, true));
            widgets.addText(recipe.fluid().getFluidType().getDescription(), 31, 11, 0xff404040, false);
            widgets.addText(Component.translatable(key + "cycle", recipe.energy(), recipe.durationTicks()), 8, 29, 0xff404040, false);
            widgets.addText(Component.translatable(key + "base", lanes, base), 8, 42, 0xff404040, false);
            widgets.addText(Component.translatable(key + "pressure"), 8, 55, 0xff404040, false);
            widgets.addText(Component.translatable(key + "oxygen", base), 8, 68, 0xff404040, false);
            widgets.addText(Component.translatable(key + "peak", base * 3 / 2), 8, 81, 0xff404040, false);
            return;
        }
        if (category.getId().equals(dev.oriontech.neoforge.registry.ModLargeGasTurbine.ID)) {
            var speeds = new EnumMap<Tier,Component>(Tier.class);
            String prefix = "emi.orionstech.large_gas_turbine.";
            for (var tier : tiers) {
                var mount = dev.oriontech.neoforge.registry.ModRotors.HOLDERS.get(tier).get();
                speeds.put(Tier.valueOf(tier.label()), Component.translatable(prefix + "holder",
                        mount.maxRpm(dev.oriontech.neoforge.turbine.LargeRotorItem.Material.STEEL)));
            }
            var selector = new RecipeTierWidget(138, 9, speeds);
            widgets.addDrawable(0, 0, 176, 96, (g, x, y, delta) -> {
                ModGuiStyle.panel(g, 0, 0, 176, 96);
                g.drawString(Minecraft.getInstance().font, speeds.get(selector.selectedTier()), 8, 71, 0xff404040, false);
            });
            widgets.add(new RecipeSlotWidget(getInputs().getFirst(), 8, 8, true));
            widgets.addText(recipe.fluid().getFluidType().getDescription(), 31, 13, 0xff404040, false);
            widgets.addText(Component.translatable(prefix + "value", decimal((double) recipe.energy()
                    * recipe.durationTicks() / recipe.fluidAmount())), 8, 35, 0xff404040, false);
            widgets.addText(Component.translatable(prefix + "cycle", recipe.durationTicks()), 8, 53, 0xff404040, false);
            widgets.add(selector);
            return;
        }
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
