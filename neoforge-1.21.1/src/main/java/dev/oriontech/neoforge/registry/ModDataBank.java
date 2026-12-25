package dev.oriontech.neoforge.registry;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.oriontech.neoforge.databank.*;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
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

/** Controller for the data-driven data bank multiblock. */
public final class ModDataBank {
    public static final ResourceLocation ID = ResourceLocation.parse("orionstech:data_bank");

    public static final DeferredBlock<MachineControllerBlock> BLOCK = ModBlocks.BLOCKS.register(
            "data_bank_controller",
            () -> new MachineControllerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3.5F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops(),
                    ID, () -> ModDataBank.ENTITY.get()));
    public static final DeferredItem<BlockItem> ITEM = ModItems.ITEMS.register(
            "data_bank_controller", () -> new BlockItem(BLOCK.get(), new Item.Properties()));
    public static final DeferredHolder<net.minecraft.world.level.block.entity.BlockEntityType<?>,
            net.minecraft.world.level.block.entity.BlockEntityType<ApiMachineControllerBlockEntity>> ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("data_bank_controller", () ->
                    net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(
                            (pos, state) -> new ApiMachineControllerBlockEntity(
                                    ModDataBank.ENTITY.get(), pos, state), BLOCK.get())
                            .build(null));

    public static final DeferredBlock<DataAccessHatch> INPUT = port("data_access_input_hatch", false);
    public static final DeferredBlock<DataAccessHatch> OUTPUT = port("data_access_output_hatch", true);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DataAccessHatch.Entity>> PORT =
            ModBlocks.BLOCK_ENTITIES.register("data_access_hatch", () -> BlockEntityType.Builder.of(
                    DataAccessHatch.Entity::new, INPUT.get(), OUTPUT.get()).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<DataBankMenu>> MENU = ModMenus.MENUS.register("data_bank",
            () -> new MenuType<>((id, inv) -> new DataBankMenu(id, null, inv.player), FeatureFlags.DEFAULT_FLAGS));

    private static DeferredBlock<DataAccessHatch> port(String id, boolean output) {
        var block = ModBlocks.BLOCKS.register(id, () -> new DataAccessHatch(output));
        ModItems.ITEMS.registerSimpleBlockItem(id, block);
        return block;
    }

    public static void initialize() {}

    private ModDataBank() {}
}
