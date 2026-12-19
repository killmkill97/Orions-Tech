package dev.oriontech.neoforge.registry;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** Controller block for the precision laser engraver multiblock. */
public final class ModPrecisionLaserEngraver {
    public static final net.minecraft.resources.ResourceLocation ID =
            net.minecraft.resources.ResourceLocation.parse("orionstech:precision_laser_engraver");

    public static final DeferredBlock<MachineControllerBlock> BLOCK = ModBlocks.BLOCKS.register(
            "precision_laser_engraver_controller",
            () -> new MachineControllerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3.5F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops(),
                    ID, () -> ModPrecisionLaserEngraver.ENTITY.get()));
    public static final DeferredItem<BlockItem> ITEM = ModItems.ITEMS.register(
            "precision_laser_engraver_controller", () -> new BlockItem(BLOCK.get(), new Item.Properties()));
    public static final DeferredHolder<net.minecraft.world.level.block.entity.BlockEntityType<?>,
            net.minecraft.world.level.block.entity.BlockEntityType<ApiMachineControllerBlockEntity>> ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("precision_laser_engraver_controller", () ->
                    net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(
                            (pos, state) -> new ApiMachineControllerBlockEntity(
                                    ModPrecisionLaserEngraver.ENTITY.get(), pos, state), BLOCK.get())
                            .build(null));

    public static void initialize() {}

    private ModPrecisionLaserEngraver() {}
}
