package dev.oriontech.neoforge.registry;

import dev.oriontech.common.OrionTech;
import dev.oriontech.neoforge.generator.*;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.menu.MachineInteractionRules;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class ModGenerators {
    public static final ResourceLocation STEAM_TURBINE = ResourceLocation.fromNamespaceAndPath(OrionTech.MOD_ID, "steam_turbine");
    public static final ResourceLocation GAS_TURBINE=ResourceLocation.parse("orionstech:gas_turbine"),COMBUSTION_GENERATOR=ResourceLocation.parse("orionstech:combustion_generator");
    public static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, OrionTech.MOD_ID);
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, OrionTech.MOD_ID);
    public static final DeferredHolder<RecipeType<?>, RecipeType<GeneratorRecipe>> RECIPE_TYPE = TYPES.register("generator", () -> new RecipeType<>() {
        @Override public String toString() { return "orionstech:generator"; }
    });
    public static final DeferredHolder<RecipeSerializer<?>, GeneratorRecipe.Serializer> SERIALIZER = SERIALIZERS.register("generator", GeneratorRecipe.Serializer::new);
    public static final DeferredHolder<RecipeType<?>, RecipeType<dev.oriontech.neoforge.machine.DataMachineRecipe>> MACHINE_TYPE = TYPES.register("machine", () -> new RecipeType<>() {});
    public static final DeferredHolder<RecipeType<?>, RecipeType<dev.oriontech.neoforge.machine.OreWashingByproductRecipe>> ORE_WASHING_BYPRODUCT_TYPE=TYPES.register("ore_washing_byproduct",()->new RecipeType<>(){});
    public static final DeferredHolder<RecipeSerializer<?>, dev.oriontech.neoforge.machine.OreWashingByproductRecipe.Serializer> ORE_WASHING_BYPRODUCT_SERIALIZER=SERIALIZERS.register("ore_washing_byproduct",dev.oriontech.neoforge.machine.OreWashingByproductRecipe.Serializer::new);
    public static final DeferredHolder<RecipeSerializer<?>, dev.oriontech.neoforge.machine.DataMachineRecipe.Serializer> MACHINE_SERIALIZER = SERIALIZERS.register("machine", dev.oriontech.neoforge.machine.DataMachineRecipe.Serializer::new);
    public static final DeferredHolder<RecipeType<?>, RecipeType<dev.oriontech.neoforge.multiblock.DataSteamFurnaceRecipe>> STEAM_FURNACE_TYPE = TYPES.register("steam_furnace", () -> new RecipeType<>() {});
    public static final DeferredHolder<RecipeSerializer<?>, dev.oriontech.neoforge.multiblock.DataSteamFurnaceRecipe.Serializer> STEAM_FURNACE_SERIALIZER = SERIALIZERS.register("steam_furnace", dev.oriontech.neoforge.multiblock.DataSteamFurnaceRecipe.Serializer::new);
    public static final DeferredBlock<GeneratorBlock> LV_STEAM_TURBINE = ModBlocks.BLOCKS.register("lv_steam_turbine", () -> new GeneratorBlock(
            BlockBehaviour.Properties.of().strength(3.0F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops(), PowerTier.LV, STEAM_TURBINE));
    public static final DeferredItem<Item> ITEM = ModItems.ITEMS.register("lv_steam_turbine", () -> new BlockItem(LV_STEAM_TURBINE.get(), new Item.Properties()));
    public static final DeferredBlock<GeneratorBlock> MV_STEAM_TURBINE = ModBlocks.BLOCKS.register("mv_steam_turbine", () -> new GeneratorBlock(
            BlockBehaviour.Properties.of().strength(3F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops(),PowerTier.MV,STEAM_TURBINE));
    public static final DeferredItem<Item> MV_ITEM=ModItems.ITEMS.register("mv_steam_turbine",()->new BlockItem(MV_STEAM_TURBINE.get(),new Item.Properties()));
    public static final DeferredBlock<GeneratorBlock> MV_GAS_TURBINE=ModBlocks.BLOCKS.register("mv_gas_turbine",()->new GeneratorBlock(BlockBehaviour.Properties.of().strength(3F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops(),PowerTier.MV,GAS_TURBINE));
    public static final DeferredItem<Item> MV_GAS_ITEM=ModItems.ITEMS.register("mv_gas_turbine",()->new BlockItem(MV_GAS_TURBINE.get(),new Item.Properties()));
    public static final DeferredBlock<GeneratorBlock> MV_COMBUSTION_GENERATOR=ModBlocks.BLOCKS.register("mv_combustion_generator",()->new GeneratorBlock(BlockBehaviour.Properties.of().strength(3F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops(),PowerTier.MV,COMBUSTION_GENERATOR));
    public static final DeferredItem<Item> MV_COMBUSTION_ITEM=ModItems.ITEMS.register("mv_combustion_generator",()->new BlockItem(MV_COMBUSTION_GENERATOR.get(),new Item.Properties()));
    public static final DeferredBlock<GeneratorBlock> HV_STEAM_TURBINE=ModBlocks.BLOCKS.register("hv_steam_turbine",()->new GeneratorBlock(BlockBehaviour.Properties.of().strength(3F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops(),PowerTier.HV,STEAM_TURBINE));
    public static final DeferredItem<Item> HV_ITEM=ModItems.ITEMS.register("hv_steam_turbine",()->new BlockItem(HV_STEAM_TURBINE.get(),new Item.Properties()));
    public static final DeferredBlock<GeneratorBlock> HV_GAS_TURBINE=ModBlocks.BLOCKS.register("hv_gas_turbine",()->new GeneratorBlock(BlockBehaviour.Properties.of().strength(3F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops(),PowerTier.HV,GAS_TURBINE));
    public static final DeferredItem<Item> HV_GAS_ITEM=ModItems.ITEMS.register("hv_gas_turbine",()->new BlockItem(HV_GAS_TURBINE.get(),new Item.Properties()));
    public static final DeferredBlock<GeneratorBlock> HV_COMBUSTION_GENERATOR=ModBlocks.BLOCKS.register("hv_combustion_generator",()->new GeneratorBlock(BlockBehaviour.Properties.of().strength(3F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops(),PowerTier.HV,COMBUSTION_GENERATOR));
    public static final DeferredItem<Item> HV_COMBUSTION_ITEM=ModItems.ITEMS.register("hv_combustion_generator",()->new BlockItem(HV_COMBUSTION_GENERATOR.get(),new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GeneratorBlockEntity>> ENTITY = ModBlocks.BLOCK_ENTITIES.register("generator", () ->
            BlockEntityType.Builder.of((pos, state) -> new GeneratorBlockEntity(ModGenerators.ENTITY.get(), pos, state,
                    ((GeneratorBlock) state.getBlock()).tier(), ((GeneratorBlock) state.getBlock()).kind()), java.util.stream.Stream.concat(java.util.stream.Stream.of(LV_STEAM_TURBINE.get(),MV_STEAM_TURBINE.get(),MV_GAS_TURBINE.get(),MV_COMBUSTION_GENERATOR.get(),HV_STEAM_TURBINE.get(),HV_GAS_TURBINE.get(),HV_COMBUSTION_GENERATOR.get()),ModUpperTiers.GENERATORS.stream().map(g->g.block().get())).toArray(net.minecraft.world.level.block.Block[]::new)).build(null));
    private static final TagKey<Item> WRENCH = TagKey.create(Registries.ITEM, ResourceLocation.parse("c:tools/wrench"));
    private static final TagKey<Item> WRENCHES = TagKey.create(Registries.ITEM, ResourceLocation.parse("c:wrenches"));
    public static void initialize() {}
    public static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ENTITY.get(), (generator, side) -> generator.fuel());
    }
    public static void interact(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel().getBlockEntity(event.getPos()) instanceof GeneratorBlockEntity generator)) return;
        var player = event.getEntity(); var held = player.getItemInHand(event.getHand());
        if (player.isShiftKeyDown() && (held.is(WRENCH) || held.is(WRENCHES))) {
            event.setCanceled(true); event.setCancellationResult(InteractionResult.SUCCESS);
            if (!event.getLevel().isClientSide) {
                var face = event.getHitVec().getDirection();
                generator.setOutput(face);
                player.displayClientMessage(Component.translatable("message.orionstech.generator.output", Component.translatable("direction.orionstech." + face.getName())), true);
            }
            return;
        }
        if (!MachineInteractionRules.canOpenGui(event)) { event.setUseBlock(TriState.FALSE); return; }
        event.setCanceled(true); event.setCancellationResult(InteractionResult.SUCCESS);
        if (!event.getLevel().isClientSide && player instanceof ServerPlayer server) server.openMenu(generator, buffer -> buffer.writeBlockPos(event.getPos()));
    }
    private ModGenerators() {}
}


