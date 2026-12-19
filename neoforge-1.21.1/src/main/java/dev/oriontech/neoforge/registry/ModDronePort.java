package dev.oriontech.neoforge.registry;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.oriontech.neoforge.drone.ConfigurationHatch;
import dev.oriontech.neoforge.drone.DroneMenu;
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

/** Controller for the data-driven drone port multiblock. */
public final class ModDronePort {
    public static final ResourceLocation ID = ResourceLocation.parse("orionstech:drone_port");

    public static final DeferredBlock<MachineControllerBlock> BLOCK = ModBlocks.BLOCKS.register(
            "drone_port_controller",
            () -> new MachineControllerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3.5F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops(),
                    ID, () -> ModDronePort.ENTITY.get()));
    public static final DeferredItem<BlockItem> ITEM = ModItems.ITEMS.register(
            "drone_port_controller", () -> new BlockItem(BLOCK.get(), new Item.Properties()));
    public static final DeferredHolder<net.minecraft.world.level.block.entity.BlockEntityType<?>,
            net.minecraft.world.level.block.entity.BlockEntityType<ApiMachineControllerBlockEntity>> ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("drone_port_controller", () ->
                    net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(
                            (pos, state) -> new ApiMachineControllerBlockEntity(
                                    ModDronePort.ENTITY.get(), pos, state), BLOCK.get())
                            .build(null));

    public static final DeferredBlock<ConfigurationHatch> HATCH = ModBlocks.BLOCKS.register(
            "configuration_hatch", () -> new ConfigurationHatch(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL).strength(3.5F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops()));
    public static final DeferredItem<BlockItem> HATCH_ITEM = ModItems.ITEMS.register(
            "configuration_hatch", () -> new BlockItem(HATCH.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ConfigurationHatch.Entity>> HATCH_ENTITY =
            ModBlocks.BLOCK_ENTITIES.register("configuration_hatch", () ->
                    BlockEntityType.Builder.of(ConfigurationHatch.Entity::new, HATCH.get()).build(null));

    public static void initialize() { DroneMenu.initialize(); }

    private ModDronePort() {}
}
