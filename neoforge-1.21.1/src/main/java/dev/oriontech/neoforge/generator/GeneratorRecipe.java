package dev.oriontech.neoforge.generator;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.oriontech.neoforge.registry.ModGenerators;
import dev.oriontech.neoforge.registry.ModLargeGasTurbine;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;

/** 데이터 팩 레시피는 vanilla RecipeManager로 리로드하고 클라이언트/EMI에도 동기화한다. */
public record GeneratorRecipe(ResourceLocation generator, Fluid fluid, int fluidAmount, int energy, int durationTicks, int minimumVoltage) implements Recipe<SingleRecipeInput> {
    public GeneratorRecipe(ResourceLocation generator,Fluid fluid,int fluidAmount,int energy){this(generator,fluid,fluidAmount,energy,1);}
    public GeneratorRecipe(ResourceLocation generator,Fluid fluid,int fluidAmount,int energy,int durationTicks){this(generator,fluid,fluidAmount,energy,durationTicks,0);}
    public boolean supportsLargeCombustionTurbine() {
        return (generator.equals(ModGenerators.COMBUSTION_GENERATOR)
                || generator.equals(dev.oriontech.neoforge.registry.ModLargeCombustionTurbine.ID))
                && minimumVoltage <= 2048 && energy <= dev.oriontech.neoforge.turbine.LargeCombustionTurbine.BASE_LIMIT;
    }
    public boolean supportsLargeGasTurbine() {
        return generator.equals(ModGenerators.GAS_TURBINE) || generator.equals(ModLargeGasTurbine.ID);
    }
    public long outputLimit(dev.oriontech.neoforge.machine.PowerTier tier){
        if(tier.voltage()<minimumVoltage)return 0;
        return tier.voltage()==minimumVoltage?Math.max(tier.voltage(),energy):tier.voltage();
    }
    public static final MapCodec<GeneratorRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("generator").forGetter(GeneratorRecipe::generator),
            BuiltInRegistries.FLUID.byNameCodec().fieldOf("fluid").forGetter(GeneratorRecipe::fluid),
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("fluid_amount").forGetter(GeneratorRecipe::fluidAmount),
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("energy").forGetter(GeneratorRecipe::energy),
            Codec.intRange(1,Integer.MAX_VALUE).optionalFieldOf("duration_ticks",1).forGetter(GeneratorRecipe::durationTicks),
            Codec.intRange(0,Integer.MAX_VALUE).optionalFieldOf("minimum_voltage",0).forGetter(GeneratorRecipe::minimumVoltage)
    ).apply(instance, GeneratorRecipe::new));
    public GeneratorRecipe {
        if (fluidAmount <= 0 || energy <= 0 || durationTicks <= 0 || fluid == net.minecraft.world.level.material.Fluids.EMPTY)
            throw new IllegalArgumentException("Generator fuel and energy must be positive, nonempty values");
    }
    public static final StreamCodec<RegistryFriendlyByteBuf, GeneratorRecipe> STREAM_CODEC = StreamCodec.of(
            (buffer, recipe) -> { buffer.writeResourceLocation(recipe.generator); buffer.writeResourceLocation(BuiltInRegistries.FLUID.getKey(recipe.fluid)); buffer.writeVarInt(recipe.fluidAmount); buffer.writeVarInt(recipe.energy); buffer.writeVarInt(recipe.durationTicks); buffer.writeVarInt(recipe.minimumVoltage); },
            buffer -> new GeneratorRecipe(buffer.readResourceLocation(), BuiltInRegistries.FLUID.get(buffer.readResourceLocation()), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt()));
    @Override public boolean matches(SingleRecipeInput input, Level level) { return false; }
    @Override public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) { return ItemStack.EMPTY; }
    @Override public boolean canCraftInDimensions(int width, int height) { return false; }
    @Override public ItemStack getResultItem(HolderLookup.Provider registries) { return ItemStack.EMPTY; }
    @Override public boolean isSpecial() { return true; }
    @Override public boolean isIncomplete() { return false; }
    @Override public RecipeSerializer<?> getSerializer() { return ModGenerators.SERIALIZER.get(); }
    @Override public RecipeType<?> getType() { return ModGenerators.RECIPE_TYPE.get(); }
    public static final class Serializer implements RecipeSerializer<GeneratorRecipe> {
        @Override public MapCodec<GeneratorRecipe> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, GeneratorRecipe> streamCodec() { return STREAM_CODEC; }
    }
}

