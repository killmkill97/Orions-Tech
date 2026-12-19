package dev.oriontech.neoforge.recipe;

import com.mojang.serialization.MapCodec;
import dev.oriontech.neoforge.hatch.HatchConversions;
import dev.oriontech.neoforge.registry.ModMolds;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;

/** vanilla 무형 조합 + 원본 해치의 저장/이름/방향 컴포넌트 보존. */
public final class HatchConversionRecipe extends ShapelessRecipe {
    private HatchConversionRecipe(ShapelessRecipe source){super(source.getGroup(),source.category(),source.getResultItem(null),source.getIngredients());}
    @Override public ItemStack assemble(CraftingInput input,HolderLookup.Provider registries){
        for(var stack:input.items())if(!stack.isEmpty()&&HatchConversions.pair(stack).isPresent())return HatchConversions.convert(stack);
        return ItemStack.EMPTY;
    }
    @Override public RecipeSerializer<?> getSerializer(){return ModMolds.HATCH_CONVERSION.get();}
    public static final class Serializer implements RecipeSerializer<HatchConversionRecipe>{
        private static final MapCodec<HatchConversionRecipe> CODEC=new ShapelessRecipe.Serializer().codec().xmap(HatchConversionRecipe::new,r->r);
        private static final StreamCodec<RegistryFriendlyByteBuf,HatchConversionRecipe> STREAM=new ShapelessRecipe.Serializer().streamCodec().map(HatchConversionRecipe::new,r->r);
        @Override public MapCodec<HatchConversionRecipe> codec(){return CODEC;}
        @Override public StreamCodec<RegistryFriendlyByteBuf,HatchConversionRecipe> streamCodec(){return STREAM;}
    }
}
