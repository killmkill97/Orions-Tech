package dev.oriontech.neoforge.machine;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.*;

public record DataMachineRecipe(String machine,List<Input> itemInputs,List<Fluid> fluidInputs,List<Output> itemOutputs,List<Fluid> fluidOutputs,int energy,int duration,List<ChanceOutput> chanceOutputs,boolean preferred, ParallelCosts parallelCosts) implements Recipe<SingleRecipeInput> {
    public DataMachineRecipe(String machine,List<Input> in,List<Fluid> fi,List<Output> out,List<Fluid> fo,int power,int ticks,List<ChanceOutput> chances,boolean preferred){
        this(machine,in,fi,out,fo,power,ticks,chances,preferred,ParallelCosts.FIXED);
    }
    public DataMachineRecipe(String machine,List<Input> in,List<Fluid> fi,List<Output> out,List<Fluid> fo,int power,int ticks){this(machine,in,fi,out,fo,power,ticks,List.of());}
    public DataMachineRecipe(String machine,List<Input> in,List<Fluid> fi,List<Output> out,List<Fluid> fo,int power,int ticks,List<ChanceOutput> chances){this(machine,in,fi,out,fo,power,ticks,chances,false);}
    public record ChanceOutput(ResourceLocation item,int count,double chance,double chanceIncreasePerTier,List<RecipeChanceProfile.TierChance> chanceByTier){
        public ChanceOutput(ResourceLocation item,int count,double chance){this(item,count,chance,0,List.of());}
        public ChanceOutput{chanceByTier=List.copyOf(chanceByTier);}
        static final Codec<ChanceOutput> CODEC=RecordCodecBuilder.create(i->i.group(
                ResourceLocation.CODEC.fieldOf("item").forGetter(ChanceOutput::item),
                Codec.intRange(1,9999).optionalFieldOf("count",1).forGetter(ChanceOutput::count),
                Codec.doubleRange(0,1).fieldOf("chance").forGetter(ChanceOutput::chance),
                Codec.doubleRange(0,1).optionalFieldOf("chance_increase_per_tier",0.0).forGetter(ChanceOutput::chanceIncreasePerTier),
                RecipeChanceProfile.TierChance.CODEC.listOf().optionalFieldOf("chance_by_tier",List.of()).forGetter(ChanceOutput::chanceByTier)
        ).apply(i,ChanceOutput::new));
    }
    public record Input(Optional<ResourceLocation> item,Optional<ResourceLocation> tag,int count,boolean consumed) {
        static final Codec<Input> CODEC=RecordCodecBuilder.create(i->i.group(ResourceLocation.CODEC.optionalFieldOf("item").forGetter(Input::item),ResourceLocation.CODEC.optionalFieldOf("tag").forGetter(Input::tag),Codec.intRange(1,9999).optionalFieldOf("count",1).forGetter(Input::count),Codec.BOOL.optionalFieldOf("consumed",true).forGetter(Input::consumed)).apply(i,Input::new));
    }
    public record Output(ResourceLocation item,int count) {
        static final Codec<Output> CODEC=RecordCodecBuilder.create(i->i.group(ResourceLocation.CODEC.fieldOf("item").forGetter(Output::item),Codec.intRange(1,9999).optionalFieldOf("count",1).forGetter(Output::count)).apply(i,Output::new));
    }
    public record Fluid(ResourceLocation fluid,int amount,ResourceLocation tag,boolean consumed,double chance) {
        public Fluid(ResourceLocation fluid,int amount){this(fluid,amount,null,true,1);}
        private static final Codec<ResourceLocation> ID=ResourceLocation.CODEC;
        static final Codec<Fluid> CODEC=RecordCodecBuilder.create(i->i.group(ID.optionalFieldOf("fluid").forGetter(f->Optional.ofNullable(f.fluid())),Codec.intRange(1,Integer.MAX_VALUE).fieldOf("amount").forGetter(Fluid::amount),ID.optionalFieldOf("tag").forGetter(f->Optional.ofNullable(f.tag())),Codec.BOOL.optionalFieldOf("consumed",true).forGetter(Fluid::consumed),Codec.doubleRange(0,1).optionalFieldOf("chance",1.0).forGetter(Fluid::chance)).apply(i,(id,n,t,c,p)->new Fluid(id.orElse(null),n,t.orElse(null),c,p)));
    }
    public static final MapCodec<DataMachineRecipe> CODEC=RecordCodecBuilder.mapCodec(i->i.group(Codec.STRING.fieldOf("machine").forGetter(DataMachineRecipe::machine),Input.CODEC.listOf().optionalFieldOf("item_inputs",List.of()).forGetter(DataMachineRecipe::itemInputs),Fluid.CODEC.listOf().optionalFieldOf("fluid_inputs",List.of()).forGetter(DataMachineRecipe::fluidInputs),Output.CODEC.listOf().optionalFieldOf("item_outputs",List.of()).forGetter(DataMachineRecipe::itemOutputs),Fluid.CODEC.listOf().optionalFieldOf("fluid_outputs",List.of()).forGetter(DataMachineRecipe::fluidOutputs),Codec.intRange(1,Integer.MAX_VALUE).fieldOf("energy_per_tick").forGetter(DataMachineRecipe::energy),Codec.intRange(1,Integer.MAX_VALUE).fieldOf("duration_ticks").forGetter(DataMachineRecipe::duration),ChanceOutput.CODEC.listOf().optionalFieldOf("chance_item_outputs",List.of()).forGetter(DataMachineRecipe::chanceOutputs),Codec.BOOL.optionalFieldOf("preferred",false).forGetter(DataMachineRecipe::preferred),
            ParallelCosts.CODEC.optionalFieldOf("parallel_costs",ParallelCosts.FIXED).forGetter(DataMachineRecipe::parallelCosts)).apply(i,DataMachineRecipe::new));
    public static final StreamCodec<RegistryFriendlyByteBuf,DataMachineRecipe> STREAM_CODEC=StreamCodec.of((b,r)->b.writeUtf(CODEC.codec().encodeStart(JsonOps.INSTANCE,r).getOrThrow().toString(),1048576),b->CODEC.codec().parse(JsonOps.INSTANCE,com.google.gson.JsonParser.parseString(b.readUtf(1048576))).getOrThrow());
    public ProcessingRecipe convert(String id,MachineKind kind){
        if(!machine.equals(kind.id())||itemInputs.size()>kind.recipeItemInputs()||fluidInputs.size()>kind.recipeFluidInputs()||fluidOutputs.size()>kind.fluidOutputs()||(itemOutputs.isEmpty()&&fluidOutputs.isEmpty()&&chanceOutputs.isEmpty())||(itemInputs.isEmpty()&&fluidInputs.isEmpty()))return null;
        if (kind == MachineKind.ROCK_GENERATOR) {
            if (itemOutputs.size() != 1 || !chanceOutputs.isEmpty() || itemOutputs.getFirst().count() > 64
                    || itemInputs.stream().anyMatch(x -> x.consumed() || x.count() != 1)
                    || fluidInputs.stream().anyMatch(x -> x.consumed() || x.amount() != 1000)) return null;
        }
        var inputs=new ArrayList<ProcessingRecipe.ItemInput>();
        if(kind==MachineKind.DISASSEMBLER){
            if(energy!=DisassemblyRecipes.POWER||duration!=DisassemblyRecipes.TICKS||itemInputs.size()!=1)return null;
            var target=itemInputs.getFirst();
            if(!target.consumed()||target.item().isEmpty()||!DisassemblyRecipes.eligible(BuiltInRegistries.ITEM.get(target.item().get())))return null;
        }
        for(var x:itemInputs){if(x.item().isEmpty()==x.tag().isEmpty())return null;var options=new ArrayList<Item>();var tags=new ArrayList<TagKey<Item>>();if(x.item().isPresent()){if(!BuiltInRegistries.ITEM.containsKey(x.item().get()))return null;options.add(BuiltInRegistries.ITEM.get(x.item().get()));}else tags.add(TagKey.create(Registries.ITEM,x.tag().get()));inputs.add(new ProcessingRecipe.ItemInput(options,tags,x.count(),x.consumed()));}
        var fi=new ArrayList<ProcessingRecipe.FluidInput>();
        var chanceFluids=new ArrayList<ProcessingRecipe.ChanceFluid>();var fo=new ArrayList<FluidStack>();var out=new ArrayList<ItemStack>();
        for(var x:fluidInputs){
            if((x.fluid()==null)==(x.tag()==null)||x.chance()!=1)return null;
            if(x.fluid()!=null&&!BuiltInRegistries.FLUID.containsKey(x.fluid()))return null;
            var exact=x.fluid()==null?FluidStack.EMPTY:new FluidStack(BuiltInRegistries.FLUID.get(x.fluid()),x.amount());
            fi.add(new ProcessingRecipe.FluidInput(exact,x.tag()==null?null:TagKey.create(Registries.FLUID,x.tag()),x.amount(),x.consumed()));
        }
        for(var x:fluidOutputs){
            if(x.tag()!=null||!x.consumed()||x.fluid()==null||!BuiltInRegistries.FLUID.containsKey(x.fluid()))return null;
            var stack=new FluidStack(BuiltInRegistries.FLUID.get(x.fluid()),x.amount());
            if(x.chance()==1)fo.add(stack);else chanceFluids.add(new ProcessingRecipe.ChanceFluid(stack,x.chance()));
        }
        for(var x:itemOutputs){if(!BuiltInRegistries.ITEM.containsKey(x.item()))return null;out.add(new ItemStack(BuiltInRegistries.ITEM.get(x.item()),x.count()));}
        if (kind == MachineKind.ROCK_GENERATOR && (out.getFirst().isEmpty() || out.getFirst().getCount() > out.getFirst().getMaxStackSize())) return null;
        var chance=new ArrayList<ProcessingRecipe.ChanceOutput>();for(var x:chanceOutputs){
            if(!BuiltInRegistries.ITEM.containsKey(x.item())||x.chanceIncreasePerTier()!=0&&!x.chanceByTier().isEmpty())return null;
            RecipeChanceProfile profile;try{profile=new RecipeChanceProfile(x.chance(),x.chanceIncreasePerTier(),x.chanceByTier());}catch(IllegalArgumentException invalid){return null;}
            chance.add(new ProcessingRecipe.ChanceOutput(new ItemStack(BuiltInRegistries.ITEM.get(x.item()),x.count()),profile));
        }return new ProcessingRecipe(id,inputs,fi,out,fo,energy,duration,chance,chanceFluids,parallelCosts);
    }
    @Override public boolean matches(SingleRecipeInput input,Level level){return false;}
    @Override public ItemStack assemble(SingleRecipeInput input,HolderLookup.Provider registries){return ItemStack.EMPTY;}
    @Override public boolean canCraftInDimensions(int w,int h){return false;}
    @Override public ItemStack getResultItem(HolderLookup.Provider registries){return ItemStack.EMPTY;}
    @Override public boolean isSpecial(){return true;}
    @Override public boolean isIncomplete(){return false;}
    @Override public RecipeSerializer<?> getSerializer(){return dev.oriontech.neoforge.registry.ModGenerators.MACHINE_SERIALIZER.get();}
    @Override public RecipeType<?> getType(){return dev.oriontech.neoforge.registry.ModGenerators.MACHINE_TYPE.get();}
    public static class Serializer implements RecipeSerializer<DataMachineRecipe>{public MapCodec<DataMachineRecipe> codec(){return CODEC;}public StreamCodec<RegistryFriendlyByteBuf,DataMachineRecipe> streamCodec(){return STREAM_CODEC;}}
}
