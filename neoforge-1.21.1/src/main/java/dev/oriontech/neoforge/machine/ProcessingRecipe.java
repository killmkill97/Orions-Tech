package dev.oriontech.neoforge.machine;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.*;

/** 슬롯 순서와 무관한 수량 입력 및 복수 아이템/유체 출력을 갖는 처리 명세. */
public record ProcessingRecipe(String id, List<ItemInput> itemsIn, List<FluidInput> fluidIngredients,
                               List<ItemStack> itemsOut, List<FluidStack> fluidsOut, int fePerTick, int duration, List<ChanceOutput> chanceOutputs, List<ChanceFluid> chanceFluids, ParallelCosts parallelCosts) {
    public ProcessingRecipe(String id,List<ItemInput> in,List<FluidInput> fi,List<ItemStack> out,List<FluidStack> fo,int power,int ticks,List<ChanceOutput> chances,List<ChanceFluid> chanceFluids){
        this(id,in,fi,out,fo,power,ticks,chances,chanceFluids,ParallelCosts.FIXED);
    }
    public record ChanceFluid(FluidStack stack,double chance) {}
    public record FluidInput(FluidStack exact, TagKey<net.minecraft.world.level.material.Fluid> tag,int amount,boolean consumed) {
        public boolean matches(FluidStack stack) {
            if (tag!=null) return stack.is(tag);
            return FluidStack.isSameFluidSameComponents(stack,exact) || exact.is(net.minecraft.world.level.material.Fluids.WATER) && exact.getFluid().isSame(stack.getFluid());
        }
        public FluidStack display() {
            if (tag==null) return exact;
            var members=net.minecraft.core.registries.BuiltInRegistries.FLUID.getTag(tag);
            return members.filter(s->s.size()>0).map(s->new FluidStack(s.get(0),amount)).orElse(FluidStack.EMPTY);
        }
    }
    public List<FluidStack> fluidsIn(){return fluidIngredients.stream().map(FluidInput::display).toList();}
    public ProcessingRecipe(String id,List<ItemInput> in,List<FluidStack> fi,List<ItemStack> out,List<FluidStack> fo,int power,int ticks,List<ChanceOutput> chances){
        this(id,in,fi.stream().map(f->new FluidInput(f.copy(),null,f.getAmount(),true)).toList(),out,fo,power,ticks,chances,List.of());
    }
    public record ChanceOutput(ItemStack stack,RecipeChanceProfile chanceProfile){
        public ChanceOutput(ItemStack stack,double chance){this(stack,RecipeChanceProfile.fixed(chance));}
        public ChanceOutput{stack=stack.copy();Objects.requireNonNull(chanceProfile);}
        public double chance(){return chanceProfile.baseChance();}
        public double chanceAt(PowerTier tier){return chanceProfile.chanceAt(tier);}
        public static ChanceOutput increasing(ItemStack stack,double baseChance,double increasePerTier){return new ChanceOutput(stack,RecipeChanceProfile.increasing(baseChance,increasePerTier));}
        public static ChanceOutput byTier(ItemStack stack,double baseChance,List<RecipeChanceProfile.TierChance> tiers){return new ChanceOutput(stack,RecipeChanceProfile.byTier(baseChance,tiers));}
    }
    public ProcessingRecipe(String id,List<ItemInput> in,List<FluidStack> fi,List<ItemStack> out,List<FluidStack> fo,int power,int ticks){this(id,in,fi,out,fo,power,ticks,List.of());}
    public ProcessingRecipe {
        chanceOutputs=List.copyOf(chanceOutputs);
        itemsIn=List.copyOf(itemsIn);fluidIngredients=List.copyOf(fluidIngredients);chanceFluids=List.copyOf(chanceFluids);
        itemsOut=itemsOut.stream().map(ItemStack::copy).toList();fluidsOut=fluidsOut.stream().map(FluidStack::copy).toList();
        if(fePerTick<=0||duration<=0||itemsOut.isEmpty()&&fluidsOut.isEmpty()&&chanceOutputs.isEmpty()&&chanceFluids.isEmpty())throw new IllegalArgumentException("Invalid processing recipe: "+id);
    }
    public PowerTier tier(){return PowerTier.forRecipePower(fePerTick);}
    public boolean matchesItem(ItemInput input, ItemStack stack) {
        return input.matches(stack) && (!input.consumed() || itemsOut.isEmpty()
                || dev.oriontech.neoforge.superstorage.SuperHatchAssembly.accepts(itemsOut.getFirst(), stack));
    }

    public record ItemInput(List<Item> options,List<TagKey<Item>> tags,int count,boolean consumed){
        public ItemInput(List<Item> options,List<TagKey<Item>> tags,int count){this(options,tags,count,true);}
        public ItemInput{options=List.copyOf(options);tags=List.copyOf(tags);if(count<=0)throw new IllegalArgumentException("count");}
        public boolean matches(ItemStack stack) {
            if (stack.isEmpty()) return false;
            if (options.contains(stack.getItem())) return true;
            for (TagKey<Item> tag : tags) if (stack.is(tag)) return true;
            return false;
        }
        public static ItemInput exact(Item item,int count){return new ItemInput(List.of(item),List.of(),count);}
        public static ItemInput catalyst(Item item){return new ItemInput(List.of(item),List.of(),1,false);}
        public static ItemInput metal(String metal,int count,Item... fallback){
            return new ItemInput(List.of(fallback),List.of(tag("ingots/"+metal),tag("dusts/"+metal)),count);
        }
        public static ItemInput tagged(String path,int count){return new ItemInput(List.of(),List.of(tag(path)),count);}
        public static ItemInput tagged(String path,int count,Item fallback){return new ItemInput(List.of(fallback),List.of(tag(path)),count);}
        private static TagKey<Item> tag(String path){return TagKey.create(Registries.ITEM,ResourceLocation.fromNamespaceAndPath("c",path));}
    }
    public static ProcessingRecipe fromLegacy(String id,MachineRecipe recipe){
        return new ProcessingRecipe(id,List.of(ItemInput.exact(recipe.input(),1)),List.of(),List.of(new ItemStack(recipe.output(),recipe.outputCount())),List.of(),recipe.fePerTick(),recipe.duration());
    }
}
