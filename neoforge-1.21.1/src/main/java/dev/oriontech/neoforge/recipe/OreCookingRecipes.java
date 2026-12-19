package dev.oriontech.neoforge.recipe;

import dev.oriontech.neoforge.machine.DustMeltingRules;
import dev.oriontech.neoforge.machine.ProcessingRecipe;
import dev.oriontech.neoforge.registry.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import java.util.*;

/** EBF 대상의 가공 광석은 화로에서 같은 단계 수율의 가루가 된다. */
public final class OreCookingRecipes {
    public interface Conditional {
        ModOreProcessing.Form form();
        ItemStack getResultItem(net.minecraft.core.HolderLookup.Provider registries);
        default boolean enabled(boolean client){
            var ore=form().ore();
            var dust=ore.dust();
            boolean producesDust=dust!=Items.AIR && getResultItem(net.minecraft.core.RegistryAccess.EMPTY).is(dust);
            if(producesDust && dust==ore.product())return true;
            return requiresEbf(ore,client)==producesDust;
        }
    }
    public static boolean requiresEbf(ModOreProcessing.Source ore,boolean client){
        var dust=ore.dust();
        if(dust!=Items.AIR&&DustMeltingRules.blocks(ProcessingRecipe.ItemInput.tagged("dusts/"+ore.metal(),1,dust),client))return true;
        var inputs=DustMeltingRules.restricted(client);
        if(ore.raw()!=null && inputs.contains(BuiltInRegistries.ITEM.getKey(ore.raw().get())))return true;
        return ModOreProcessing.FORMS.stream().anyMatch(f->f.ore()==ore&&inputs.contains(f.item().getId()));
    }
    private static ModOreProcessing.Form form(Ingredient input){
        var items=input.getItems();if(items.length!=1)throw new IllegalArgumentException("Ore cooking requires one exact processed ore item");
        return ModOreProcessing.find(items[0].getItem()).orElseThrow(()->new IllegalArgumentException("Unknown processed ore ingredient"));
    }
    public static final class Smelting extends SmeltingRecipe implements Conditional {
        private final ModOreProcessing.Form form;
        public Smelting(String group,CookingBookCategory category,Ingredient input,ItemStack result,float xp,int time){super(group,category,input,result,xp,time);form=OreCookingRecipes.form(input);}
        @Override public ModOreProcessing.Form form(){return form;}
        @Override public boolean matches(SingleRecipeInput input,Level level){return super.matches(input,level)&&enabled(level!=null&&level.isClientSide);}
        @Override public RecipeSerializer<?> getSerializer(){return ModOreProcessing.SMELTING.get();}
    }
    public static final class Blasting extends BlastingRecipe implements Conditional {
        private final ModOreProcessing.Form form;
        public Blasting(String group,CookingBookCategory category,Ingredient input,ItemStack result,float xp,int time){super(group,category,input,result,xp,time);form=OreCookingRecipes.form(input);}
        @Override public ModOreProcessing.Form form(){return form;}
        @Override public boolean matches(SingleRecipeInput input,Level level){return super.matches(input,level)&&enabled(level!=null&&level.isClientSide);}
        @Override public RecipeSerializer<?> getSerializer(){return ModOreProcessing.BLASTING.get();}
    }
    public static RecipeSerializer<Smelting> smeltingSerializer(){return new SimpleCookingSerializer<>(Smelting::new,200);}
    public static RecipeSerializer<Blasting> blastingSerializer(){return new SimpleCookingSerializer<>(Blasting::new,100);}

    public static boolean permitsOutput(ItemStack input,ItemStack output,boolean client){
        var form=ModOreProcessing.find(input.getItem());
        return form.isEmpty() || !requiresEbf(form.get().ore(),client) || output.is(form.get().ore().dust());
    }

    public static void registerDustRoutes(net.neoforged.neoforge.event.AddReloadListenerEvent event){
        var manager=event.getServerResources().getRecipeManager();
        event.addListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener)resources->addDustRoutes(manager));
    }

    private static void addDustRoutes(RecipeManager manager){
        var recipes=new ArrayList<RecipeHolder<?>>(manager.getOrderedRecipes());
        for(var form:ModOreProcessing.FORMS){
            var dust=form.ore().dust();
            if(dust==Items.AIR || dust==form.ore().product())continue;
            String path="ore_dust/"+form.ore().metal()+"/"+form.stage().id();
            var input=Ingredient.of(form.item().get());
            var result=new ItemStack(dust,form.yield());
            var smelting=ResourceLocation.fromNamespaceAndPath("orionstech",path+"_smelting");
            var blasting=ResourceLocation.fromNamespaceAndPath("orionstech",path+"_blasting");
            if(manager.byKey(smelting).isEmpty())recipes.add(new RecipeHolder<>(smelting,new Smelting("",CookingBookCategory.MISC,input,result,0.7F,200)));
            if(manager.byKey(blasting).isEmpty())recipes.add(new RecipeHolder<>(blasting,new Blasting("",CookingBookCategory.MISC,input,result,0.7F,100)));
        }
        if(recipes.size()!=manager.getRecipes().size())manager.replaceRecipes(recipes);
    }
    private OreCookingRecipes(){}
}
