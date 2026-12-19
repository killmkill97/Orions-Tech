package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.pipe.PipeSize;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.core.registries.Registries;
import dev.oriontech.common.OrionTech;
import dev.oriontech.neoforge.recipe.FixedShapedRecipe;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import java.util.List;

/** 144mB를 한 금속 단위로 사용하는 공용 가공 형태/몰드 명세. */
public final class ModMolds {
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS=DeferredRegister.create(Registries.RECIPE_SERIALIZER,OrionTech.MOD_ID);
    public static final DeferredHolder<RecipeSerializer<?>,FixedShapedRecipe.Serializer> FIXED_SHAPED=
        SERIALIZERS.register("crafting_fixed_shaped",FixedShapedRecipe.Serializer::new);
    public static final DeferredHolder<RecipeSerializer<?>,dev.oriontech.neoforge.recipe.HatchConversionRecipe.Serializer> HATCH_CONVERSION=
        SERIALIZERS.register("hatch_conversion",dev.oriontech.neoforge.recipe.HatchConversionRecipe.Serializer::new);
    public static final DeferredItem<Item> EMPTY_MOLD=ModItems.ITEMS.registerSimpleItem("empty_mold");
    public record Form(String id,String tag,int amount,DeferredItem<Item> mold){}
    public static final List<Form> FORMS=List.of(
        form("ingot","ingots",144),form("plate","plates",144),form("ring","rings",72),
        form("rod","rods",72),form("rotor","rotors",576),form("foil","foils",72));
    // Pipe molds have no casting volume. Only the extruder accepts them.
    public static final List<DeferredItem<Item>> PIPE_MOLDS=java.util.Arrays.stream(PipeSize.values())
            .map(size->ModItems.ITEMS.registerSimpleItem(size.id+"_pipe_mold")).toList();
    public static boolean isPipeMold(ItemStack stack){
        for(var mold:PIPE_MOLDS)if(stack.is(mold.get()))return true;
        return false;
    }
    private static Form form(String id,String tag,int amount){
        return new Form(id,tag,amount,ModItems.ITEMS.registerSimpleItem(id+"_mold"));
    }
    public static void initialize(){}
    private ModMolds(){}
}
