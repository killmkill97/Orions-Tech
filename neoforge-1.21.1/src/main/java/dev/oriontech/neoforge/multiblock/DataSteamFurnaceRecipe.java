package dev.oriontech.neoforge.multiblock;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.oriontech.neoforge.registry.ModGenerators;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

import java.util.List;

/** JSON 명세인 강철 생산식. 진행 훅은 증기 용광로의 내부 GUI 저장소를 처리한다. */
public record DataSteamFurnaceRecipe(List<Input> itemInputs, Output itemOutput,
                                     int durationTicks, int steamPerTick, int priority)
        implements Recipe<SingleRecipeInput> {
    public record Input(List<ResourceLocation> items, int count) {
        static final Codec<Input> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ResourceLocation.CODEC.listOf().fieldOf("items").forGetter(Input::items),
                Codec.intRange(1, 9999).optionalFieldOf("count", 1).forGetter(Input::count)
        ).apply(instance, Input::new));

        public Input {
            items = List.copyOf(items);
            if (items.isEmpty() || count < 1) throw new IllegalArgumentException("Steam furnace input must have items and a positive count");
        }

        public boolean matches(ItemStack stack) {
            return !stack.isEmpty() && items.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        }
    }

    public record Output(ResourceLocation item, int count) {
        static final Codec<Output> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ResourceLocation.CODEC.fieldOf("item").forGetter(Output::item),
                Codec.intRange(1, 9999).optionalFieldOf("count", 1).forGetter(Output::count)
        ).apply(instance, Output::new));

        public Output {
            if (count < 1) throw new IllegalArgumentException("Steam furnace output count must be positive");
        }

        public ItemStack stack() {
            var result = BuiltInRegistries.ITEM.get(item);
            return result == net.minecraft.world.item.Items.AIR ? ItemStack.EMPTY : new ItemStack(result, count);
        }
    }

    public static final MapCodec<DataSteamFurnaceRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Input.CODEC.listOf().fieldOf("item_inputs").forGetter(DataSteamFurnaceRecipe::itemInputs),
            Output.CODEC.fieldOf("item_output").forGetter(DataSteamFurnaceRecipe::itemOutput),
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("duration_ticks").forGetter(DataSteamFurnaceRecipe::durationTicks),
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("steam_per_tick").forGetter(DataSteamFurnaceRecipe::steamPerTick),
            Codec.INT.optionalFieldOf("priority", 0).forGetter(DataSteamFurnaceRecipe::priority)
    ).apply(instance, DataSteamFurnaceRecipe::new));

    public DataSteamFurnaceRecipe {
        itemInputs = List.copyOf(itemInputs);
        if (itemInputs.isEmpty() || durationTicks < 1 || steamPerTick < 1)
            throw new IllegalArgumentException("Steam furnace recipes require inputs, duration, and steam consumption");
    }

    public boolean matches(List<ItemStack> stacks) {
        int[] available = new int[stacks.size()];
        for (int i = 0; i < stacks.size(); i++) available[i] = stacks.get(i).getCount();
        for (Input input : itemInputs) {
            int remaining = input.count();
            for (int i = 0; i < stacks.size() && remaining > 0; i++) {
                if (!input.matches(stacks.get(i))) continue;
                int used = Math.min(available[i], remaining);
                available[i] -= used;
                remaining -= used;
            }
            if (remaining > 0) return false;
        }
        return true;
    }

    public boolean accepts(ItemStack stack) {
        return itemInputs.stream().anyMatch(input -> input.matches(stack));
    }

    @Override public boolean matches(SingleRecipeInput input, Level level) { return false; }
    @Override public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) { return itemOutput.stack(); }
    @Override public boolean canCraftInDimensions(int width, int height) { return false; }
    @Override public ItemStack getResultItem(HolderLookup.Provider registries) { return itemOutput.stack(); }
    @Override public boolean isSpecial() { return true; }
    @Override public boolean isIncomplete() { return false; }
    @Override public RecipeSerializer<?> getSerializer() { return ModGenerators.STEAM_FURNACE_SERIALIZER.get(); }
    @Override public RecipeType<?> getType() { return ModGenerators.STEAM_FURNACE_TYPE.get(); }

    public static final class Serializer implements RecipeSerializer<DataSteamFurnaceRecipe> {
        public MapCodec<DataSteamFurnaceRecipe> codec() { return CODEC; }
        public StreamCodec<RegistryFriendlyByteBuf, DataSteamFurnaceRecipe> streamCodec() {
            return StreamCodec.of((buffer, recipe) -> buffer.writeUtf(CODEC.codec()
                            .encodeStart(com.mojang.serialization.JsonOps.INSTANCE, recipe).getOrThrow().toString(), 32767),
                    buffer -> CODEC.codec().parse(com.mojang.serialization.JsonOps.INSTANCE,
                            com.google.gson.JsonParser.parseString(buffer.readUtf(32767))).getOrThrow());
        }
    }
}
