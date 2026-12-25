package dev.oriontech.neoforge.registry;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** Controller for the data-driven large combustion turbine multiblock. */
public final class ModLargeCombustionTurbine {
    public static final ResourceLocation ID = ResourceLocation.parse("orionstech:large_combustion_generator");

    public static final DeferredBlock<MachineControllerBlock> BLOCK = ModBlocks.BLOCKS.register(
            "large_combustion_generator_controller",
            () -> new MachineControllerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3.5F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops(),
                    ID, () -> ModLargeCombustionTurbine.ENTITY.get()));
    public static final DeferredItem<BlockItem> ITEM = ModItems.ITEMS.register(
            "large_combustion_generator_controller", () -> new BlockItem(BLOCK.get(), new Item.Properties()));
    public static final DeferredHolder<net.minecraft.world.level.block.entity.BlockEntityType<?>,
            net.minecraft.world.level.block.entity.BlockEntityType<ApiMachineControllerBlockEntity>> ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("large_combustion_generator_controller", () ->
                    net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(
                            (pos, state) -> new ApiMachineControllerBlockEntity(
                                    ModLargeCombustionTurbine.ENTITY.get(), pos, state), BLOCK.get())
                            .build(null));

    public static void initialize() {}

    private ModLargeCombustionTurbine() {}
}
