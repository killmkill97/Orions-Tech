package dev.oriontech.neoforge.coke;

import dev.oriontech.neoforge.registry.ModItems;
import dev.oriontech.neoforge.registry.ModPetroleum;
import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.*;

public enum CokeRecipe {
    LOGS(320,0,2), COAL(400,10_000,1);
    public final int ticks, fluidAmount, count;
    CokeRecipe(int ticks,int fluidAmount,int count) { this.ticks=ticks;this.fluidAmount=fluidAmount;this.count=count; }
    public ItemStack output() { return new ItemStack(this==LOGS?Items.CHARCOAL:ModItems.COKE.get(),count); }
    public FluidStack fluidOutput() {
        return fluidAmount == 0 ? FluidStack.EMPTY : new FluidStack(ModPetroleum.COAL_TAR.fluid().get(),fluidAmount);
    }
    public boolean matches(ItemStack stack) { return this==LOGS?stack.is(ItemTags.LOGS):stack.is(Items.COAL); }
    public static CokeRecipe find(ItemStack input) { for(var recipe:values())if(recipe.matches(input))return recipe;return null; }
}
