package dev.oriontech.neoforge.substation;

import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.substation.block.*;
import dev.oriontech.neoforge.substation.block.entity.*;
import dev.oriontech.neoforge.substation.menu.SubstationMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.bus.api.IEventBus;
import java.util.*;

public final class Substation {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("orionstech");
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("orionstech");
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES = DeferredRegister.create(net.minecraft.core.registries.Registries.BLOCK_ENTITY_TYPE, "orionstech");
    private static final DeferredRegister<MenuType<?>> MENU_TYPES = DeferredRegister.create(net.minecraft.core.registries.Registries.MENU, "orionstech");
    private static final Map<PowerTier, DeferredBlock<SubstationBatteryBlock>> BATTERY_BLOCKS =
            new LinkedHashMap<>();
    public static final DeferredBlock<SubstationControllerBlock> CONTROLLER =
            BLOCKS.registerBlock(
                    "substation_controller",
                    SubstationControllerBlock::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(4.0F, 8.0F)
                            .sound(SoundType.METAL)
            );

    public static final DeferredItem<BlockItem> CONTROLLER_ITEM =
            ITEMS.registerSimpleBlockItem("substation_controller", CONTROLLER);

    public static final DeferredBlock<ActiveTransformerBlock> ACTIVE_TRANSFORMER = BLOCKS.registerBlock(
            "active_transformer", ActiveTransformerBlock::new, metalProperties());
    public static final DeferredBlock<Block> HIGH_CURRENT_CASING = BLOCKS.registerBlock(
            "high_current_safety_casing", Block::new, metalProperties());
    public static final DeferredBlock<Block> MANAGEMENT_UNIT = BLOCKS.registerBlock(
            "active_transform_management_unit", Block::new, metalProperties());

    private static BlockBehaviour.Properties metalProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(4.0F, 8.0F).sound(SoundType.METAL);
    }

    public static final DeferredBlock<Block> CASING =
            BLOCKS.registerBlock(
                    "substation_casing",
                    Block::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(3.0F, 6.0F)
                            .sound(SoundType.METAL)
            );

    public static final DeferredItem<BlockItem> CASING_ITEM =
            ITEMS.registerSimpleBlockItem("substation_casing", CASING);

    public static final DeferredBlock<Block> GLASS =
            BLOCKS.registerBlock(
                    "substation_glass",
                    SubstationGlassBlock::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_LIGHT_BLUE)
                            .strength(1.0F, 3.0F)
                            .sound(SoundType.GLASS)
                            .noOcclusion()
            );

    public static final DeferredItem<BlockItem> GLASS_ITEM =
            ITEMS.registerSimpleBlockItem("substation_glass", GLASS);

    public static final DeferredBlock<Block> COOLING_FAN =
            BLOCKS.registerBlock(
                    "substation_cooling_fan",
                    Block::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(2.0F, 4.0F)
                            .sound(SoundType.METAL)
            );

    public static final DeferredItem<BlockItem> COOLING_FAN_ITEM =
            ITEMS.registerSimpleBlockItem("substation_cooling_fan", COOLING_FAN);

    public static final DeferredBlock<SubstationCoolantPortBlock> FLUID_COOLANT_PORT =
            BLOCKS.registerBlock(
                    "substation_fluid_coolant_port",
                    SubstationCoolantPortBlock::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(2.0F, 4.0F)
                            .sound(SoundType.METAL)
            );

    public static final DeferredItem<BlockItem> FLUID_COOLANT_PORT_ITEM =
            ITEMS.registerSimpleBlockItem("substation_fluid_coolant_port", FLUID_COOLANT_PORT);

    public static final DeferredBlock<SubstationChemicalCoolantPortBlock> CHEMICAL_COOLANT_PORT =
            BLOCKS.registerBlock(
                    "substation_chemical_coolant_port",
                    SubstationChemicalCoolantPortBlock::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(2.0F, 4.0F)
                            .sound(SoundType.METAL)
            );

    public static final DeferredItem<BlockItem> CHEMICAL_COOLANT_PORT_ITEM =
            ITEMS.registerSimpleBlockItem("substation_chemical_coolant_port", CHEMICAL_COOLANT_PORT);

    public static final DeferredBlock<Block> FUSE =
            BLOCKS.registerBlock(
                    "substation_fuse",
                    Block::new,
                    BlockBehaviour.Properties.of()
                            .mapColor(MapColor.METAL)
                            .strength(1.5F, 3.0F)
                            .sound(SoundType.METAL)
            );

    public static final DeferredItem<BlockItem> FUSE_ITEM =
            ITEMS.registerSimpleBlockItem("substation_fuse", FUSE);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SubstationControllerBlockEntity>>
            CONTROLLER_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register(
                    "substation_controller",
                    () -> BlockEntityType.Builder.of(
                            SubstationControllerBlockEntity::new,
                            CONTROLLER.get(), ACTIVE_TRANSFORMER.get()
                    ).build(null)
            );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SubstationCoolantPortBlockEntity>>
            FLUID_COOLANT_PORT_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register(
                    "substation_fluid_coolant_port",
                    () -> BlockEntityType.Builder.of(
                            SubstationCoolantPortBlockEntity::new,
                            FLUID_COOLANT_PORT.get()
                    ).build(null)
            );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SubstationCoolantPortBlockEntity>>
            CHEMICAL_COOLANT_PORT_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register(
                    "substation_chemical_coolant_port",
                    () -> BlockEntityType.Builder.of(
                            SubstationCoolantPortBlockEntity::new,
                            CHEMICAL_COOLANT_PORT.get()
                    ).build(null)
            );
    public static final DeferredHolder<MenuType<?>, MenuType<SubstationMenu>> CONTROLLER_MENU =
            MENU_TYPES.register(
                    "substation_controller",
                    () -> new MenuType<>(SubstationMenu::new, FeatureFlags.DEFAULT_FLAGS)
            );

    public static Block battery(PowerTier tier) { return BATTERY_BLOCKS.get(tier).get(); }
    public static Block lvBattery() { return battery(PowerTier.LV); }

    private static void registerBattery(PowerTier tier) {
        String id = tier.name().toLowerCase(Locale.ROOT) + "_substation_battery";
        DeferredBlock<SubstationBatteryBlock> block = BLOCKS.registerBlock(
                id,
                properties -> new SubstationBatteryBlock(properties, tier),
                BlockBehaviour.Properties.of()
                        .mapColor(MapColor.METAL)
                        .strength(2.0F, 4.0F)
                        .sound(SoundType.METAL)
        );
        ITEMS.registerSimpleBlockItem(id, block);
        BATTERY_BLOCKS.put(tier, block);
    }

    public static void register(IEventBus bus) {
        ITEMS.registerSimpleBlockItem(ACTIVE_TRANSFORMER);
        ITEMS.registerSimpleBlockItem(HIGH_CURRENT_CASING);
        ITEMS.registerSimpleBlockItem(MANAGEMENT_UNIT);
        for (var tier : PowerTier.values()) registerBattery(tier);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITY_TYPES.register(bus);
        MENU_TYPES.register(bus);
        bus.addListener((RegisterCapabilitiesEvent event) -> event.registerBlockEntity(
            Capabilities.FluidHandler.BLOCK, FLUID_COOLANT_PORT_BLOCK_ENTITY.get(), (port, side) -> port.getFluidHandler()));
        bus.addListener((net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey().location().getNamespace().equals("orionstech") &&
                event.getTabKey().location().getPath().equals("main"))
                ITEMS.getEntries().forEach(item -> event.accept(item.get()));
        });
    }
}
