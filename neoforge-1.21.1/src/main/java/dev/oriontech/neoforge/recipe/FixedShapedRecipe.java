package dev.oriontech.neoforge.recipe;

import com.mojang.serialization.MapCodec;
import dev.oriontech.neoforge.registry.ModMolds;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

/** 망치의 상대 위치를 구별하는, 좌우 반전 없는 shaped 조합. */
public final class FixedShapedRecipe extends ShapedRecipe {
    private FixedShapedRecipe(ShapedRecipe source) {
        super(source.getGroup(),source.category(),source.pattern,source.getResultItem(null),source.showNotification());
    }
    @Override public boolean matches(CraftingInput input,Level level) {
        if(input.width()!=getWidth()||input.height()!=getHeight())return false;
        for(int i=0;i<input.size();i++)if(!getIngredients().get(i).test(input.getItem(i)))return false;
        return true;
    }
    @Override public RecipeSerializer<?> getSerializer(){return ModMolds.FIXED_SHAPED.get();}
    public static final class Serializer implements RecipeSerializer<FixedShapedRecipe> {
        private static final MapCodec<FixedShapedRecipe> CODEC=ShapedRecipe.Serializer.CODEC.xmap(FixedShapedRecipe::new,r->r);
        private static final StreamCodec<RegistryFriendlyByteBuf,FixedShapedRecipe> STREAM=ShapedRecipe.Serializer.STREAM_CODEC.map(FixedShapedRecipe::new,r->r);
        @Override public MapCodec<FixedShapedRecipe> codec(){return CODEC;}
        @Override public StreamCodec<RegistryFriendlyByteBuf,FixedShapedRecipe> streamCodec(){return STREAM;}
    }
}
