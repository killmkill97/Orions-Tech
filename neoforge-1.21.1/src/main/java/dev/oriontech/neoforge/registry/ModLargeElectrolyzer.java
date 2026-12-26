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

/** Controller for the data-driven large electrolyzer multiblock. */
public final class ModLargeElectrolyzer {
    public static final int HEAT_PER_TICK = 256;
    public static final ResourceLocation ID = ResourceLocation.parse("orionstech:large_electrolyzer");

    public static final DeferredBlock<MachineControllerBlock> BLOCK = ModBlocks.BLOCKS.register(
            "large_electrolyzer_controller",
            () -> new MachineControllerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3.5F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops(),
                    ID, () -> ModLargeElectrolyzer.ENTITY.get()));
    public static final DeferredItem<BlockItem> ITEM = ModItems.ITEMS.register(
            "large_electrolyzer_controller", () -> new BlockItem(BLOCK.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ApiMachineControllerBlockEntity>> ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("large_electrolyzer_controller", () ->
                    BlockEntityType.Builder.of(
                            (pos, state) -> new ApiMachineControllerBlockEntity(
                                    ModLargeElectrolyzer.ENTITY.get(), pos, state), BLOCK.get())
                            .build(null));

    public static void registerRuntime() {
        ApiContent.registerDedicatedController(ID, () -> new ItemStack(ITEM.get()));
        RecipeMultiblockOverclockRuntime.register(ID);
    }

    public static void initialize() {}

    private ModLargeElectrolyzer() {}
}
