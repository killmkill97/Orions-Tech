package dev.oriontech.neoforge.machine;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.oriontech.neoforge.registry.ModGenerators;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

/** 자동 생성되는 광물 처리 레시피에 데이터로 확률형 부산물을 덧붙인다. */
public record OreWashingByproductRecipe(String ore,ResourceLocation item,int count,double chance,double chanceIncreasePerTier,java.util.List<RecipeChanceProfile.TierChance> chanceByTier,String machine) implements Recipe<SingleRecipeInput> {
 public OreWashingByproductRecipe(String ore,ResourceLocation item,int count,double chance){this(ore,item,count,chance,0,java.util.List.of(),MachineKind.ORE_WASHER.id());}
 public OreWashingByproductRecipe{chanceByTier=java.util.List.copyOf(chanceByTier);}
 public static final MapCodec<OreWashingByproductRecipe> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
  Codec.STRING.fieldOf("ore").forGetter(OreWashingByproductRecipe::ore),ResourceLocation.CODEC.fieldOf("item").forGetter(OreWashingByproductRecipe::item),
  Codec.intRange(1,9999).optionalFieldOf("count",1).forGetter(OreWashingByproductRecipe::count),Codec.doubleRange(0,1).fieldOf("chance").forGetter(OreWashingByproductRecipe::chance),
  Codec.doubleRange(0,1).optionalFieldOf("chance_increase_per_tier",0.0).forGetter(OreWashingByproductRecipe::chanceIncreasePerTier),
  RecipeChanceProfile.TierChance.CODEC.listOf().optionalFieldOf("chance_by_tier",java.util.List.of()).forGetter(OreWashingByproductRecipe::chanceByTier),
  Codec.stringResolver(value->value, id->switch(id){
   case "crusher","ore_washer","ore_concentrator","electrolyzer" -> id;
   default -> null;
  })
    .optionalFieldOf("machine",MachineKind.ORE_WASHER.id()).forGetter(OreWashingByproductRecipe::machine)).apply(i,OreWashingByproductRecipe::new));
 public RecipeChanceProfile chanceProfile(){return new RecipeChanceProfile(chance,chanceIncreasePerTier,chanceByTier);}
 public static final StreamCodec<RegistryFriendlyByteBuf,OreWashingByproductRecipe> STREAM_CODEC=StreamCodec.of((buffer,recipe)->buffer.writeUtf(CODEC.codec().encodeStart(JsonOps.INSTANCE,recipe).getOrThrow().toString(),1048576),buffer->CODEC.codec().parse(JsonOps.INSTANCE,com.google.gson.JsonParser.parseString(buffer.readUtf(1048576))).getOrThrow());
 @Override public boolean matches(SingleRecipeInput in,Level level){return false;}
 @Override public ItemStack assemble(SingleRecipeInput in,HolderLookup.Provider registries){return ItemStack.EMPTY;}
 @Override public boolean canCraftInDimensions(int width,int height){return false;}
 @Override public ItemStack getResultItem(HolderLookup.Provider registries){return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(item),count);}
 @Override public boolean isSpecial(){return true;}
 @Override public RecipeSerializer<?> getSerializer(){return ModGenerators.ORE_WASHING_BYPRODUCT_SERIALIZER.get();}
 @Override public RecipeType<?> getType(){return ModGenerators.ORE_WASHING_BYPRODUCT_TYPE.get();}
 public static class Serializer implements RecipeSerializer<OreWashingByproductRecipe>{
  public MapCodec<OreWashingByproductRecipe> codec(){return CODEC;}
  public StreamCodec<RegistryFriendlyByteBuf,OreWashingByproductRecipe> streamCodec(){return STREAM_CODEC;}
 }
}
