package dev.oriontech.neoforge.registry;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.registry.ApiContent;
import dev.oriontech.neoforge.multiblock.RecipeMultiblockOverclockRuntime;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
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

/** Controller for the data-driven large metal forming multiblock. */
public final class ModMetalForming {
    public static final ResourceLocation ID = ResourceLocation.parse("orionstech:large_metal_forming_complex");

    public static final DeferredBlock<MachineControllerBlock> BLOCK = ModBlocks.BLOCKS.register(
            "large_metal_forming_complex_controller",
            () -> new MachineControllerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3.5F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops(),
                    ID, () -> ModMetalForming.ENTITY.get()));
    public static final DeferredItem<BlockItem> ITEM = ModItems.ITEMS.register(
            "large_metal_forming_complex_controller", () -> new BlockItem(BLOCK.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ApiMachineControllerBlockEntity>> ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("large_metal_forming_complex_controller", () ->
                    BlockEntityType.Builder.of(
                            (pos, state) -> new ApiMachineControllerBlockEntity(
                                    ModMetalForming.ENTITY.get(), pos, state), BLOCK.get())
                            .build(null));

    public static void registerRuntime() {
        ApiContent.registerDedicatedController(ID, () -> new ItemStack(ITEM.get()));
        RecipeMultiblockOverclockRuntime.register(ID);
        dev.oriontech.neoforge.me.ActiveCrafting.register(ID, dev.oriontech.neoforge.multiblock.MetalForming.CRAFTING);
    }

    public static void initialize() {}

    private ModMetalForming() {}
}
