package dev.oriontech.neoforge.recipe;

import dev.oriontech.neoforge.machine.*;
import dev.oriontech.neoforge.registry.ModOreProcessing;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import java.util.Set;

/** 금속 가루의 실제 EBF 입력 조건은 리로드/동기화된 공통 규칙으로 판정한다. */
public final class MetalDustSmelting extends SmeltingRecipe {
    private static final Set<String> EXCLUDED=Set.of("magmatter","q_ball","computronium","solder_alloy","stainless_steel","kanthal","molybdenum");
    private final String metal;
    private final ProcessingRecipe.ItemInput dust;
    public MetalDustSmelting(String group,CookingBookCategory category,Ingredient input,ItemStack result,float xp,int time){
        super(group,category,input,result,xp,time);
        var items=input.getItems();if(items.length!=1)throw new IllegalArgumentException("One exact dust ingredient required");
        var id=BuiltInRegistries.ITEM.getKey(items[0].getItem());if(!id.getPath().endsWith("_dust"))throw new IllegalArgumentException("Dust required");
        metal=id.getPath().substring(0,id.getPath().length()-5);dust=ProcessingRecipe.ItemInput.tagged("dusts/"+metal,1,items[0].getItem());
    }
    public boolean enabled(boolean client){return !EXCLUDED.contains(metal)&&!DustMeltingRules.blocks(dust,client);}
    public static boolean blocked(ItemStack stack,boolean client){
        if(stack.isEmpty())return false;var id=BuiltInRegistries.ITEM.getKey(stack.getItem());
        if(!id.getNamespace().equals("orionstech")||!id.getPath().endsWith("_dust"))return false;
        String metal=id.getPath().substring(0,id.getPath().length()-5);
        return EXCLUDED.contains(metal)||DustMeltingRules.blocks(ProcessingRecipe.ItemInput.tagged("dusts/"+metal,1,stack.getItem()),client);
    }
    @Override public boolean matches(SingleRecipeInput input,Level level){return super.matches(input,level)&&enabled(level!=null&&level.isClientSide);}
    @Override public RecipeSerializer<?> getSerializer(){return ModOreProcessing.METAL_DUST_SMELTING.get();}
}
