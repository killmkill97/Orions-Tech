package dev.oriontech.neoforge.machine;

import dev.oriontech.neoforge.registry.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.*;
import static dev.oriontech.neoforge.machine.ProcessingRecipe.ItemInput.exact;

public final class OreProcessingRecipes {
    public static List<ProcessingRecipe> forMachine(MachineKind kind){
        var result=new ArrayList<ProcessingRecipe>();
        for(var ore:ModOreProcessing.SOURCES){
            var crushed=ore.crushed().get();var washed=ModOreProcessing.form(ore,ModOreProcessing.Stage.WASHED).item().get();
            var concentrated=ModOreProcessing.form(ore,ModOreProcessing.Stage.CONCENTRATED).item().get();var ultra=ModOreProcessing.form(ore,ModOreProcessing.Stage.SUPERCONCENTRATED).item().get();
            switch(kind){
                case ORE_WASHER -> result.add(withExtraYield(new ProcessingRecipe(ore.metal(),List.of(exact(crushed,1)),List.of(new FluidStack(Fluids.WATER,1000)),List.of(new ItemStack(washed)),List.of(),64,100),washed));
                case ORE_CONCENTRATOR -> result.add(withExtraYield(new ProcessingRecipe(ore.metal(),List.of(exact(washed,1)),List.of(),List.of(new ItemStack(concentrated)),List.of(),256,120),concentrated));
                case ELECTROLYZER -> result.add(withExtraYield(new ProcessingRecipe("ore_"+ore.metal(),List.of(exact(concentrated,1)),List.of(),List.of(new ItemStack(ultra)),List.of(),1024,160),ultra));
                default -> {}
            }
        }
        return List.copyOf(result);
    }
    private static ProcessingRecipe withExtraYield(ProcessingRecipe recipe,Item product){
        return new ProcessingRecipe(recipe.id(),recipe.itemsIn(),recipe.fluidsIn(),recipe.itemsOut(),recipe.fluidsOut(),recipe.fePerTick(),recipe.duration(),List.of(ProcessingRecipe.ChanceOutput.increasing(new ItemStack(product),0.2,0.1)));
    }
    private OreProcessingRecipes(){}
    /** 서버 처리와 EMI가 동일한 JSON을 읽는다. 결과는 기계의 기존 탐색 캐시에 저장된다. */
    public static List<ProcessingRecipe> withByproducts(MachineKind kind,List<ProcessingRecipe> recipes,net.minecraft.world.item.crafting.RecipeManager manager){
        if(manager==null)return recipes;
        var extras=new HashMap<String,List<ProcessingRecipe.ChanceOutput>>();
        for(var holder:manager.getAllRecipesFor(ModGenerators.ORE_WASHING_BYPRODUCT_TYPE.get())){
            var data=holder.value();
            if(!kind.id().equals(data.machine()))continue;
            if(!net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(data.item()))continue;
            extras.computeIfAbsent(data.ore(),key->new ArrayList<>()).add(new ProcessingRecipe.ChanceOutput(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(data.item()),data.count()),data.chanceProfile()));
        }
        if(extras.isEmpty())return recipes;
        return recipes.stream().map(recipe->{
            String id=recipe.id();
            if(kind==MachineKind.CRUSHER){
                // 원석과 광석 블록만 한 번씩 판정하고 주괴 분쇄는 제외한다.
                if(id.startsWith("ore/"))id=id.substring("ore/".length());
                else if(id.startsWith("raw_"))id=id.substring("raw_".length());
                else return recipe;
            }else if(kind==MachineKind.ELECTROLYZER){
                if(!id.startsWith("ore_"))return recipe;
                id=id.substring("ore_".length());
            }
            var added=extras.get(id);
            if(added==null)return recipe;
            var chances=new ArrayList<>(recipe.chanceOutputs());
            chances.addAll(added);
            return new ProcessingRecipe(recipe.id(),recipe.itemsIn(),recipe.fluidIngredients(),recipe.itemsOut(),recipe.fluidsOut(),recipe.fePerTick(),recipe.duration(),chances,recipe.chanceFluids());
        }).toList();
    }
}
