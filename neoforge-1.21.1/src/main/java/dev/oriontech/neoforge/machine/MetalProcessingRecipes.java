package dev.oriontech.neoforge.machine;

import dev.oriontech.neoforge.registry.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.*;
import static dev.oriontech.neoforge.machine.ProcessingRecipe.ItemInput.*;

/** 금속과 가공 형태의 공통 명세에서 추출/압출/응고를 생성한다. */
public final class MetalProcessingRecipes {
    private static final Map<MachineKind,List<ProcessingRecipe>> RECIPES=new EnumMap<>(MachineKind.class);
    private record Filtered(List<ProcessingRecipe> source,Set<ResourceLocation> restricted,List<ProcessingRecipe> recipes,Set<String> blockedIds){}
    private static volatile Filtered server,client;
    public static void invalidateFilters(){server=null;client=null;}
    static boolean autoRecipes(String metal){return !metal.equals("osmiridium");}
    public static boolean dustBlocked(String recipeId,boolean client){
        return snapshot(RECIPES.getOrDefault(MachineKind.EXTRACTOR,List.of()),client).blockedIds.contains(recipeId);
    }
    public static void generate(Map<MachineKind,List<ProcessingRecipe>> target){
        var extrude=new ArrayList<ProcessingRecipe>();var extract=new ArrayList<ProcessingRecipe>();var solidify=new ArrayList<ProcessingRecipe>();
        for(var metal:ModMoltenMetals.METALS){
            if(!autoRecipes(metal.id()))continue;
            Item ingot=item(metal.id(),"ingot");
            for(var form:ModMolds.FORMS){
                Item output=item(metal.id(),form.id());if(output==Items.AIR)continue;
                String id=metal.id()+"/"+form.id();
                var input=tagged(form.tag()+"/"+metal.id(),1,output);
                extract.add(new ProcessingRecipe(id,List.of(input),List.of(),List.of(),List.of(new FluidStack(metal.fluid().get(),form.amount())),4,100));
                solidify.add(new ProcessingRecipe(id,List.of(catalyst(form.mold().get())),List.of(new FluidStack(metal.fluid().get(),form.amount())),List.of(new ItemStack(output)),List.of(),4,100));
                if(!form.id().equals("ingot")&&ingot!=Items.AIR){
                    int ingots=Math.max(1,form.amount()/144),count=Math.max(1,144/form.amount());
                    extrude.add(new ProcessingRecipe(id,List.of(tagged("ingots/"+metal.id(),ingots,ingot),catalyst(form.mold().get())),List.of(),List.of(new ItemStack(output,count)),List.of(),32,160));
                }
            }
            // 가루는 몰드로 성형하지 않는다. 기존 EBF 조건부 액화만 유지한다.
            Item dust=item(metal.id(),"dust");
            if(dust!=Items.AIR)extract.add(new ProcessingRecipe(metal.id()+"/dust",List.of(tagged("dusts/"+metal.id(),1,dust)),List.of(),List.of(),List.of(new FluidStack(metal.fluid().get(),144)),4,100));
        }
        RECIPES.put(MachineKind.EXTRUDER,List.copyOf(extrude));RECIPES.put(MachineKind.EXTRACTOR,List.copyOf(extract));RECIPES.put(MachineKind.FLUID_SOLIDIFIER,List.copyOf(solidify));
        target.putAll(RECIPES);
    }
    private static Item item(String metal,String form){
        var id=ResourceLocation.fromNamespaceAndPath("orionstech",metal+"_"+form);
        if(!BuiltInRegistries.ITEM.containsKey(id))id=ResourceLocation.withDefaultNamespace(metal+"_"+form);
        return BuiltInRegistries.ITEM.get(id);
    }
    public static List<ProcessingRecipe> filteredExtractor(List<ProcessingRecipe> recipes,boolean onClient){
        return snapshot(recipes,onClient).recipes;
    }
    private static Filtered snapshot(List<ProcessingRecipe> recipes,boolean onClient){
        var blocked=DustMeltingRules.restricted(onClient);var cache=onClient?client:server;
        if(cache!=null&&cache.source==recipes&&cache.restricted.equals(blocked))return cache;
        var denied=new HashSet<String>();
        for(var r:recipes)if(r.id().endsWith("/dust")&&DustMeltingRules.blocks(r.itemsIn().getFirst(),onClient))denied.add(r.id());
        var filtered=recipes.stream().filter(r->!denied.contains(r.id())).toList();
        cache=new Filtered(recipes,blocked,filtered,Set.copyOf(denied));if(onClient)client=cache;else server=cache;return cache;
    }
    private MetalProcessingRecipes(){}
}
