package dev.oriontech.neoforge.registry;

import dev.oriontech.common.OrionTech;
import dev.oriontech.neoforge.logistics.LongDistanceKind;
import dev.oriontech.neoforge.logistics.LongDistancePipeBlock;
import dev.oriontech.neoforge.logistics.LongDistanceTerminalBlock;
import dev.oriontech.neoforge.logistics.LongDistanceTerminalBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** 장거리 아이템/유체 링크 콘텐츠 및 capability 등록. */
public final class ModLongDistance {
    public static final DeferredBlock<LongDistanceTerminalBlock> ITEM_TERMINAL = ModBlocks.BLOCKS.register(
            "long_distance_item_terminal", () -> new LongDistanceTerminalBlock(terminalProperties(), LongDistanceKind.ITEM));
    public static final DeferredBlock<LongDistancePipeBlock> ITEM_PIPE = ModBlocks.BLOCKS.register(
            "long_distance_item_pipe", () -> new LongDistancePipeBlock(pipeProperties(), LongDistanceKind.ITEM));
    public static final DeferredBlock<LongDistanceTerminalBlock> FLUID_TERMINAL = ModBlocks.BLOCKS.register(
            "long_distance_fluid_terminal", () -> new LongDistanceTerminalBlock(terminalProperties(), LongDistanceKind.FLUID));
    public static final DeferredBlock<LongDistancePipeBlock> FLUID_PIPE = ModBlocks.BLOCKS.register(
            "long_distance_fluid_pipe", () -> new LongDistancePipeBlock(pipeProperties(), LongDistanceKind.FLUID));

    public static final DeferredBlock<LongDistanceTerminalBlock> INTEGRATED_TERMINAL = ModBlocks.BLOCKS.register(
            "long_distance_integrated_terminal", () -> new LongDistanceTerminalBlock(terminalProperties(), LongDistanceKind.INTEGRATED));
    public static final DeferredBlock<LongDistancePipeBlock> INTEGRATED_PIPE = ModBlocks.BLOCKS.register(
            "long_distance_integrated_pipe", () -> new LongDistancePipeBlock(pipeProperties(), LongDistanceKind.INTEGRATED));

    public static final DeferredItem<Item> INTEGRATED_TERMINAL_ITEM = ModItems.ITEMS.register("long_distance_integrated_terminal",
            () -> (Item) new BlockItem(INTEGRATED_TERMINAL.get(), new Item.Properties()));
    public static final DeferredItem<Item> INTEGRATED_PIPE_ITEM = ModItems.ITEMS.register("long_distance_integrated_pipe",
            () -> (Item) new BlockItem(INTEGRATED_PIPE.get(), new Item.Properties()));
    public static final DeferredItem<Item> ITEM_TERMINAL_ITEM = ModItems.ITEMS.register("long_distance_item_terminal",
            () -> (Item) new BlockItem(ITEM_TERMINAL.get(), new Item.Properties()));
    public static final DeferredItem<Item> ITEM_PIPE_ITEM = ModItems.ITEMS.register("long_distance_item_pipe",
            () -> (Item) new BlockItem(ITEM_PIPE.get(), new Item.Properties()));
    public static final DeferredItem<Item> FLUID_TERMINAL_ITEM = ModItems.ITEMS.register("long_distance_fluid_terminal",
            () -> (Item) new BlockItem(FLUID_TERMINAL.get(), new Item.Properties()));
    public static final DeferredItem<Item> FLUID_PIPE_ITEM = ModItems.ITEMS.register("long_distance_fluid_pipe",
            () -> (Item) new BlockItem(FLUID_PIPE.get(), new Item.Properties()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LongDistanceTerminalBlockEntity>> ITEM_TERMINAL_ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("long_distance_item_terminal", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new LongDistanceTerminalBlockEntity(itemTerminalEntity(), pos, state, LongDistanceKind.ITEM),
                    ITEM_TERMINAL.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LongDistanceTerminalBlockEntity>> FLUID_TERMINAL_ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("long_distance_fluid_terminal", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new LongDistanceTerminalBlockEntity(fluidTerminalEntity(), pos, state, LongDistanceKind.FLUID),
                    FLUID_TERMINAL.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LongDistanceTerminalBlockEntity>> INTEGRATED_TERMINAL_ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("long_distance_integrated_terminal", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new LongDistanceTerminalBlockEntity(integratedTerminalEntity(), pos, state, LongDistanceKind.INTEGRATED),
                    INTEGRATED_TERMINAL.get()).build(null));

    public static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, INTEGRATED_TERMINAL_ENTITY.get(), (be, side) -> be.items());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, INTEGRATED_TERMINAL_ENTITY.get(), (be, side) -> be.fluids());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ITEM_TERMINAL_ENTITY.get(), (be, side) -> be.items());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, FLUID_TERMINAL_ENTITY.get(), (be, side) -> be.fluids());
    }
    private static BlockBehaviour.Properties terminalProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F, 6.0F).sound(SoundType.METAL).noOcclusion();
    }
    private static BlockBehaviour.Properties pipeProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.5F, 4.0F).sound(SoundType.METAL).noOcclusion();
    }
    private static BlockEntityType<LongDistanceTerminalBlockEntity> itemTerminalEntity() { return ITEM_TERMINAL_ENTITY.get(); }
    private static BlockEntityType<LongDistanceTerminalBlockEntity> fluidTerminalEntity() { return FLUID_TERMINAL_ENTITY.get(); }
    private static BlockEntityType<LongDistanceTerminalBlockEntity> integratedTerminalEntity() { return INTEGRATED_TERMINAL_ENTITY.get(); }
    public static void initialize() {}
    private ModLongDistance() {}
}
