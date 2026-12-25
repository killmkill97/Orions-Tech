package dev.kmutliblock.registry;

import dev.kmutliblock.Kmutliblock;
import dev.kmutliblock.block.CoilBlock;
import dev.kmutliblock.block.EnergyInputHatchBlock;
import dev.kmutliblock.block.EnergyOutputHatchBlock;
import dev.kmutliblock.block.FluidHatchBlock;
import dev.kmutliblock.block.ItemBusBlock;
import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.ParallelHatchBlock;
import dev.kmutliblock.block.entity.EnergyInputHatchBlockEntity;
import dev.kmutliblock.block.entity.EnergyOutputHatchBlockEntity;
import dev.kmutliblock.block.entity.FluidHatchBlockEntity;
import dev.kmutliblock.block.entity.ItemBusBlockEntity;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.block.entity.ParallelHatchBlockEntity;
import dev.kmutliblock.multiblock.MachineDefinition;
import dev.kmutliblock.multiblock.MultiblockDefinitions;
import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.multiblock.StructureDefinitionBuilder;
import dev.kmutliblock.voltage.NFVoltageTier;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.network.IContainerFactory;

/** Registrations kept by the standalone multiblock API. */
public final class ApiContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Kmutliblock.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Kmutliblock.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Kmutliblock.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, Kmutliblock.MOD_ID);
    private static final Map<net.minecraft.resources.ResourceLocation, java.util.function.Supplier<ItemStack>>
            DEDICATED_CONTROLLERS = new java.util.concurrent.ConcurrentHashMap<>();
    public static final net.minecraft.resources.ResourceLocation TEST_MULTIBLOCK_ID =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Kmutliblock.MOD_ID, "test_multiblock");

    public static final DeferredBlock<MachineControllerBlock> MACHINE_CONTROLLER = BLOCKS.registerBlock(
            "machine_controller", MachineControllerBlock::new, machineProperties());
    public static final DeferredBlock<MachineControllerBlock> TEST_MULTIBLOCK_CONTROLLER = BLOCKS.registerBlock(
            "test_multiblock_controller",
            properties -> new MachineControllerBlock(properties, TEST_MULTIBLOCK_ID), machineProperties());
    public static final DeferredBlock<Block> HEAT_RESISTANT_CASING =
            BLOCKS.registerSimpleBlock("heat_resistant_casing", machineProperties());

    public static final Map<NFVoltageTier, DeferredBlock<ItemBusBlock>> ITEM_INPUT_BUSES =
            new EnumMap<>(NFVoltageTier.class);
    public static final Map<NFVoltageTier, DeferredBlock<ItemBusBlock>> ITEM_OUTPUT_BUSES =
            new EnumMap<>(NFVoltageTier.class);
    public static final Map<NFVoltageTier, DeferredBlock<EnergyInputHatchBlock>> ENERGY_INPUT_HATCHES =
            new EnumMap<>(NFVoltageTier.class);
    public static final Map<NFVoltageTier, DeferredBlock<EnergyOutputHatchBlock>> ENERGY_OUTPUT_HATCHES =
            new EnumMap<>(NFVoltageTier.class);
    public static final List<DeferredBlock<EnergyInputHatchBlock>> ALL_ENERGY_INPUT_HATCHES = new ArrayList<>();
    public static final List<DeferredBlock<ItemBusBlock>> SUPER_ITEM_BUSES = new ArrayList<>();
    public static final List<DeferredBlock<FluidHatchBlock>> SUPER_FLUID_HATCHES = new ArrayList<>();
    public static final List<DeferredBlock<EnergyOutputHatchBlock>> ALL_ENERGY_OUTPUT_HATCHES = new ArrayList<>();
    public static final DeferredBlock<dev.oriontech.neoforge.laser.LaserPorts.Distributor> LASER_DISTRIBUTOR =
            registerPart("laser_distributor", dev.oriontech.neoforge.laser.LaserPorts.Distributor::new);
    public static final net.neoforged.neoforge.registries.DeferredHolder<BlockEntityType<?>, BlockEntityType<dev.oriontech.neoforge.laser.LaserPorts.SplitterEntity>>
            LASER_DISTRIBUTOR_ENTITY = BLOCK_ENTITIES.register("laser_distributor", () ->
            BlockEntityType.Builder.of(dev.oriontech.neoforge.laser.LaserPorts.SplitterEntity::new, LASER_DISTRIBUTOR.get()).build(null));
    public static final Map<NFVoltageTier, DeferredBlock<FluidHatchBlock>> FLUID_INPUT_HATCHES =
            new EnumMap<>(NFVoltageTier.class);
    public static final Map<NFVoltageTier, DeferredBlock<FluidHatchBlock>> FLUID_OUTPUT_HATCHES =
            new EnumMap<>(NFVoltageTier.class);
    public static final Map<NFVoltageTier, DeferredBlock<ParallelHatchBlock>> PARALLEL_HATCHES =
            new EnumMap<>(NFVoltageTier.class);
    public static final Map<String, DeferredBlock<CoilBlock>> COILS = new java.util.LinkedHashMap<>();

    public static final net.neoforged.neoforge.registries.DeferredHolder<BlockEntityType<?>, BlockEntityType<ApiMachineControllerBlockEntity>>
            MACHINE_CONTROLLER_BLOCK_ENTITY = BLOCK_ENTITIES.register("machine_controller", () ->
            BlockEntityType.Builder.of(ApiMachineControllerBlockEntity::new,
                    MACHINE_CONTROLLER.get(), TEST_MULTIBLOCK_CONTROLLER.get()).build(null));
    public static final net.neoforged.neoforge.registries.DeferredHolder<BlockEntityType<?>, BlockEntityType<ItemBusBlockEntity>>
            ITEM_BUS_BLOCK_ENTITY = BLOCK_ENTITIES.register("item_bus", () ->
            BlockEntityType.Builder.of(ItemBusBlockEntity::new, itemBusBlocks()).build(null));
    public static final net.neoforged.neoforge.registries.DeferredHolder<BlockEntityType<?>, BlockEntityType<EnergyInputHatchBlockEntity>>
            ENERGY_INPUT_HATCH_BLOCK_ENTITY = BLOCK_ENTITIES.register("energy_input_hatch", () ->
            BlockEntityType.Builder.of(EnergyInputHatchBlockEntity::new, ALL_ENERGY_INPUT_HATCHES.stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));
    public static final net.neoforged.neoforge.registries.DeferredHolder<BlockEntityType<?>, BlockEntityType<EnergyOutputHatchBlockEntity>>
            ENERGY_OUTPUT_HATCH_BLOCK_ENTITY = BLOCK_ENTITIES.register("energy_output_hatch", () ->
            BlockEntityType.Builder.of(EnergyOutputHatchBlockEntity::new, ALL_ENERGY_OUTPUT_HATCHES.stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));
    public static final net.neoforged.neoforge.registries.DeferredHolder<BlockEntityType<?>, BlockEntityType<FluidHatchBlockEntity>>
            FLUID_HATCH_BLOCK_ENTITY = BLOCK_ENTITIES.register("fluid_hatch", () ->
            BlockEntityType.Builder.of(FluidHatchBlockEntity::new, fluidHatchBlocks()).build(null));
    public static final net.neoforged.neoforge.registries.DeferredHolder<BlockEntityType<?>, BlockEntityType<ParallelHatchBlockEntity>>
            PARALLEL_HATCH_BLOCK_ENTITY = BLOCK_ENTITIES.register("parallel_hatch", () ->
            BlockEntityType.Builder.of(ParallelHatchBlockEntity::new, blockArray(PARALLEL_HATCHES)).build(null));

    public static final net.neoforged.neoforge.registries.DeferredHolder<MenuType<?>, MenuType<dev.kmutliblock.menu.MachineControllerMenu>>
            MACHINE_CONTROLLER_MENU = MENUS.register("machine_controller",
            () -> new MenuType<>((IContainerFactory<dev.kmutliblock.menu.MachineControllerMenu>)
                    dev.kmutliblock.menu.MachineControllerMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static void addCreativeItems(CreativeModeTab.Output output) {
        output.accept(MACHINE_CONTROLLER.get());
        output.accept(TEST_MULTIBLOCK_CONTROLLER.get());
        addStructureTools(output);
        MultiblockDefinitions.all().stream()
                .filter(definition -> !definition.id().equals(TEST_MULTIBLOCK_ID)
                        && !DEDICATED_CONTROLLERS.containsKey(definition.id()))
                .forEach(definition -> output.accept(controllerStack(definition)));
        output.accept(HEAT_RESISTANT_CASING.get());
        output.accept(LASER_DISTRIBUTOR.get());
        ITEM_INPUT_BUSES.values().forEach(block -> output.accept(block.get()));
        ITEM_OUTPUT_BUSES.values().forEach(block -> output.accept(block.get()));
        SUPER_ITEM_BUSES.forEach(block -> output.accept(block.get()));
        ALL_ENERGY_INPUT_HATCHES.forEach(block -> output.accept(block.get()));
        ALL_ENERGY_OUTPUT_HATCHES.forEach(block -> output.accept(block.get()));
        FLUID_INPUT_HATCHES.values().forEach(block -> output.accept(block.get()));
        FLUID_OUTPUT_HATCHES.values().forEach(block -> output.accept(block.get()));
        SUPER_FLUID_HATCHES.forEach(block -> output.accept(block.get()));
        PARALLEL_HATCHES.values().forEach(block -> output.accept(block.get()));
    }

    static {
        ITEMS.registerSimpleBlockItem("machine_controller", MACHINE_CONTROLLER);
        ITEMS.registerSimpleBlockItem("test_multiblock_controller", TEST_MULTIBLOCK_CONTROLLER);
        ITEMS.registerSimpleBlockItem("heat_resistant_casing", HEAT_RESISTANT_CASING);
        for (NFVoltageTier tier : NFVoltageTier.gridEngineeringTiers()) {
            registerTierParts(tier);
        }
        for (var storage : dev.oriontech.neoforge.superstorage.SuperStorageTier.values()) {
            NFVoltageTier tier = NFVoltageTier.valueOf(storage.name());
            for (boolean input : new boolean[]{true, false}) {
                String suffix = (input ? "input_hatch_" : "output_hatch_") + tier.id();
                SUPER_ITEM_BUSES.add(registerPart("super_item_" + suffix, p -> new ItemBusBlock(p, tier,
                        input ? PartRole.ITEM_INPUT : PartRole.ITEM_OUTPUT, storage.itemCapacity())));
                SUPER_FLUID_HATCHES.add(registerPart("super_fluid_" + suffix, p -> new FluidHatchBlock(p, tier,
                        input ? PartRole.FLUID_INPUT : PartRole.FLUID_OUTPUT, storage.fluidCapacity())));
            }
        }
        for (dev.kmutliblock.coil.CoilTier.Definition tier : dev.kmutliblock.coil.CoilTier.definitions()) {
            String material = tier.materialId();
            String path = switch (material) {
                case "cupronickel", "kanthal", "nichrome" -> "api_" + material + "_coil";
                default -> material + "_coil";
            };
            DeferredBlock<CoilBlock> coil = BLOCKS.registerBlock(path,
                    properties -> new CoilBlock(properties, material, tier.tierName(),
                            material.equals("nichrome") ? dev.oriontech.neoforge.material.MetalTints.NICHROME : 0xFFB0B0B0), machineProperties());
            COILS.put(material, coil);
            ITEMS.registerSimpleBlockItem(path, coil);
        }
    }

    public static final net.neoforged.neoforge.registries.DeferredHolder<MenuType<?>, MenuType<dev.kmutliblock.menu.ItemBusMenu>> ITEM_BUS_MENU = MENUS.register("item_bus", () -> new MenuType<>((IContainerFactory<dev.kmutliblock.menu.ItemBusMenu>) dev.kmutliblock.menu.ItemBusMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final net.neoforged.neoforge.registries.DeferredHolder<MenuType<?>, MenuType<dev.kmutliblock.menu.FluidHatchMenu>> FLUID_HATCH_MENU = MENUS.register("fluid_hatch", () -> new MenuType<>((IContainerFactory<dev.kmutliblock.menu.FluidHatchMenu>) dev.kmutliblock.menu.FluidHatchMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final net.neoforged.neoforge.registries.DeferredHolder<MenuType<?>, MenuType<dev.kmutliblock.menu.EnergyInputHatchMenu>> ENERGY_INPUT_HATCH_MENU = MENUS.register("energy_input_hatch", () -> new MenuType<>((IContainerFactory<dev.kmutliblock.menu.EnergyInputHatchMenu>) dev.kmutliblock.menu.EnergyInputHatchMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final net.neoforged.neoforge.registries.DeferredHolder<MenuType<?>, MenuType<dev.kmutliblock.menu.ParallelHatchMenu>> PARALLEL_HATCH_MENU = MENUS.register("parallel_hatch", () -> new MenuType<>(dev.kmutliblock.menu.ParallelHatchMenu::new, FeatureFlags.DEFAULT_FLAGS));

    private ApiContent() { }

    private static void addStructureTools(CreativeModeTab.Output output) {
        output.accept(MULTIBLOCK_PATTERN_TOOL.get());
        output.accept(MULTIBLOCK_AREA_SELECTOR.get());
        output.accept(MULTIBLOCK_CONNECTED_SELECTOR.get());
        output.accept(MULTIBLOCK_CONSTRUCTION_TERMINAL.get());
    }

    public static void registerTestDefinition() {
        var casing = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Kmutliblock.MOD_ID, "heat_resistant_casing");
        var pattern = new StructureDefinitionBuilder("main")
                .casing(casing)
                .controllerOffset(1, 0, 1)
                .layer("AAA", "A#A", "AAA")
                .layer("AIA", "ABA", "AOA")
                .layer("AEA", "AAA", "AAA")
                .controller('#')
                .blocks('A', casing)
                .key('I', new dev.kmutliblock.multiblock.KeyDefinition(Set.of(), Set.of(), false, false))
                .key('O', new dev.kmutliblock.multiblock.KeyDefinition(Set.of(), Set.of(), false, false))
                .key('E', new dev.kmutliblock.multiblock.KeyDefinition(Set.of(), Set.of(), false, false))
                .tag('B', net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Kmutliblock.MOD_ID, "coils"))
                .allowParts('I', PartRole.ITEM_INPUT)
                .allowParts('O', PartRole.ITEM_OUTPUT)
                .allowParts('E', PartRole.ENERGY_INPUT)
                .minimumParts(PartRole.ITEM_INPUT, 1)
                .minimumParts(PartRole.ITEM_OUTPUT, 1)
                .minimumParts(PartRole.ENERGY_INPUT, 1)
                .build();
        MultiblockDefinitions.registerBuiltinDefinition(new MachineDefinition(
                TEST_MULTIBLOCK_ID, TEST_MULTIBLOCK_ID, Component.translatable("block.kmutliblock.test_multiblock_controller"),
                Map.of("main", pattern), Map.of()));
    }

    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.item.Item,
            dev.kmutliblock.item.MultiblockPatternToolItem> MULTIBLOCK_PATTERN_TOOL =
            ITEMS.register("multiblock_pattern_tool",
                    () -> new dev.kmutliblock.item.MultiblockPatternToolItem(new net.minecraft.world.item.Item.Properties().stacksTo(1)));
    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.item.Item,
            dev.kmutliblock.item.MultiblockAreaSelectorItem> MULTIBLOCK_AREA_SELECTOR =
            ITEMS.register("multiblock_area_selector",
                    () -> new dev.kmutliblock.item.MultiblockAreaSelectorItem(new net.minecraft.world.item.Item.Properties().stacksTo(1)));
    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.item.Item,
            dev.kmutliblock.item.MultiblockConnectedSelectorItem> MULTIBLOCK_CONNECTED_SELECTOR =
            ITEMS.register("multiblock_connected_selector",
                    () -> new dev.kmutliblock.item.MultiblockConnectedSelectorItem(new net.minecraft.world.item.Item.Properties().stacksTo(1)));
    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.item.Item,
            dev.kmutliblock.item.MultiblockConstructionTerminalItem> MULTIBLOCK_CONSTRUCTION_TERMINAL =
            ITEMS.register("multiblock_construction_terminal",
                    () -> new dev.kmutliblock.item.MultiblockConstructionTerminalItem(new net.minecraft.world.item.Item.Properties().stacksTo(1)));

    private static ItemStack controllerStack(MachineDefinition definition) {
        ItemStack stack = controllerStack(definition.id());
        stack.set(DataComponents.CUSTOM_NAME, definition.displayName());
        return stack;
    }

    public static ItemStack controllerStack(net.minecraft.resources.ResourceLocation definitionId) {
        java.util.function.Supplier<ItemStack> dedicated = DEDICATED_CONTROLLERS.get(definitionId);
        if (dedicated != null) return dedicated.get().copy();
        var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(definitionId);
        if (block instanceof dev.kmutliblock.block.MultiblockController controller
                && definitionId.equals(controller.machineId())) return new ItemStack(block);
        ItemStack stack = new ItemStack(MACHINE_CONTROLLER.get());
        CompoundTag blockEntityData = new CompoundTag();
        blockEntityData.putString("SelectedDefinition", definitionId.toString());
        BlockItem.setBlockEntityData(stack, MACHINE_CONTROLLER_BLOCK_ENTITY.get(), blockEntityData);
        return stack;
    }

    public static void registerDedicatedController(net.minecraft.resources.ResourceLocation definitionId,
            java.util.function.Supplier<ItemStack> stackFactory) {
        DEDICATED_CONTROLLERS.put(definitionId, stackFactory);
    }

    public static void register(IEventBus modBus) {
        registerLegacyAliases();
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);
        modBus.addListener(ApiContent::registerCapabilities);
    }

    /** Registry codecs resolve old world IDs on read and write the canonical OT ID on save. */
    private static void registerLegacyAliases() {
        for (var tier : ENERGY_INPUT_HATCHES.keySet()) {
            String oldTier = switch (tier) {
                case EV -> "shv";
                case IV -> "chv";
                case LUV -> "plv";
                default -> tier.id();
            };
            for (String prefix : List.of("energy_input_hatch_", "energy_output_hatch_", "fluid_input_hatch_",
                    "fluid_output_hatch_", "item_input_bus_", "item_output_bus_")) {
                legacyBlock(prefix + oldTier, prefix + tier.id());
            }
            if (PARALLEL_HATCHES.containsKey(tier)) legacyBlock("parallel_hatch_" + oldTier, "parallel_hatch_" + tier.id());
        }
        for (String path : List.of("machine_controller", "test_multiblock_controller", "heat_resistant_casing")) {
            legacyBlock(path, path);
        }
        COILS.forEach((material, block) -> legacyBlock(material + "_coil", block.getId().getPath()));
        for (String tool : List.of("multiblock_pattern_tool", "multiblock_area_selector",
                "multiblock_connected_selector", "multiblock_construction_terminal")) {
            ITEMS.addAlias(legacyId(tool), ResourceLocation.fromNamespaceAndPath(Kmutliblock.MOD_ID, tool));
        }
        for (String type : List.of("energy_input_hatch", "energy_output_hatch", "fluid_hatch",
                "item_bus", "parallel_hatch", "machine_controller")) {
            BLOCK_ENTITIES.addAlias(legacyId(type), ResourceLocation.fromNamespaceAndPath(Kmutliblock.MOD_ID, type));
        }
    }

    private static ResourceLocation legacyId(String path) {
        return ResourceLocation.fromNamespaceAndPath("kmutliblock", path);
    }

    private static void legacyBlock(String oldPath, String path) {
        var id = ResourceLocation.fromNamespaceAndPath(Kmutliblock.MOD_ID, path);
        BLOCKS.addAlias(legacyId(oldPath), id);
        ITEMS.addAlias(legacyId(oldPath), id);
    }

    public static DeferredBlock<EnergyInputHatchBlock> energyInputHatch(NFVoltageTier tier) {
        return ENERGY_INPUT_HATCHES.get(tier);
    }

    public static DeferredBlock<EnergyOutputHatchBlock> energyOutputHatch(NFVoltageTier tier) {
        return ENERGY_OUTPUT_HATCHES.get(tier);
    }

    public static DeferredBlock<FluidHatchBlock> fluidInputHatch(NFVoltageTier tier) {
        return FLUID_INPUT_HATCHES.get(tier);
    }

    public static DeferredBlock<FluidHatchBlock> fluidOutputHatch(NFVoltageTier tier) {
        return FLUID_OUTPUT_HATCHES.get(tier);
    }

    private static void registerTierParts(NFVoltageTier tier) {
        registerBus(tier, PartRole.ITEM_INPUT, ITEM_INPUT_BUSES);
        registerBus(tier, PartRole.ITEM_OUTPUT, ITEM_OUTPUT_BUSES);
        for (int amps : List.of(2, 4, 8, 16)) {
            String suffix = tier.id() + (amps == 2 ? "" : "_" + amps + "a");
            var input = registerPart("energy_input_hatch_" + suffix, p -> new EnergyInputHatchBlock(p, tier, amps));
            var output = registerPart("energy_output_hatch_" + suffix, p -> new EnergyOutputHatchBlock(p, tier, amps));
            ALL_ENERGY_INPUT_HATCHES.add(input);
            ALL_ENERGY_OUTPUT_HATCHES.add(output);
            if (amps == 2) {
                ENERGY_INPUT_HATCHES.put(tier, input);
                ENERGY_OUTPUT_HATCHES.put(tier, output);
            }
        }
        if (dev.oriontech.neoforge.laser.LaserPorts.TIERS.contains(tier)) {
            for (int amps : List.of(64, 128, 256)) {
                String suffix = tier.id() + "_" + amps + "a";
                ALL_ENERGY_INPUT_HATCHES.add(registerPart("laser_input_hatch_" + suffix,
                        p -> new dev.oriontech.neoforge.laser.LaserPorts.Input(p, tier, amps)));
                ALL_ENERGY_INPUT_HATCHES.add(registerPart("laser_collector_input_hatch_" + suffix,
                        p -> new dev.oriontech.neoforge.laser.LaserPorts.Collector(p, tier, amps)));
                ALL_ENERGY_OUTPUT_HATCHES.add(registerPart("laser_output_hatch_" + suffix,
                        p -> new dev.oriontech.neoforge.laser.LaserPorts.Output(p, tier, amps)));
            }
        }
        registerTierBlock("fluid_input_hatch_" + tier.id(), p -> new FluidHatchBlock(p, tier, PartRole.FLUID_INPUT), FLUID_INPUT_HATCHES, tier);
        registerTierBlock("fluid_output_hatch_" + tier.id(), p -> new FluidHatchBlock(p, tier, PartRole.FLUID_OUTPUT), FLUID_OUTPUT_HATCHES, tier);
        if (ParallelHatchBlock.maxCoresForTier(tier) > 0) {
            DeferredBlock<ParallelHatchBlock> hatch = BLOCKS.registerBlock(
                    "parallel_hatch_" + tier.id(), p -> new ParallelHatchBlock(p, tier), machineProperties());
            PARALLEL_HATCHES.put(tier, hatch);
            ITEMS.registerSimpleBlockItem("parallel_hatch_" + tier.id(), hatch);
        }
    }

    private static void registerBus(NFVoltageTier tier, PartRole role, Map<NFVoltageTier, DeferredBlock<ItemBusBlock>> map) {
        String path = (role == PartRole.ITEM_INPUT ? "item_input_bus_" : "item_output_bus_") + tier.id();
        DeferredBlock<ItemBusBlock> bus = BLOCKS.registerBlock(path,
                p -> new ItemBusBlock(p, tier, role), machineProperties());
        map.put(tier, bus);
        ITEMS.registerSimpleBlockItem(path, bus);
    }

    private static <T extends Block> void registerTierBlock(String id,
            java.util.function.Function<BlockBehaviour.Properties, T> factory,
            Map<NFVoltageTier, DeferredBlock<T>> map, NFVoltageTier tier) {
        map.put(tier, registerPart(id, factory));
    }

    private static <T extends Block> DeferredBlock<T> registerPart(String id,
            java.util.function.Function<BlockBehaviour.Properties, T> factory) {
        DeferredBlock<T> block = BLOCKS.registerBlock(id, factory, machineProperties());
        ITEMS.registerSimpleBlockItem(id, block);
        return block;
    }

    private static Block[] itemBusBlocks() {
        List<Block> blocks = new ArrayList<>();
        ITEM_INPUT_BUSES.values().forEach(h -> blocks.add(h.get()));
        ITEM_OUTPUT_BUSES.values().forEach(h -> blocks.add(h.get()));
        SUPER_ITEM_BUSES.forEach(h -> blocks.add(h.get()));
        return blocks.toArray(Block[]::new);
    }

    private static Block[] fluidHatchBlocks() {
        List<Block> blocks = new ArrayList<>();
        FLUID_INPUT_HATCHES.values().forEach(h -> blocks.add(h.get()));
        FLUID_OUTPUT_HATCHES.values().forEach(h -> blocks.add(h.get()));
        SUPER_FLUID_HATCHES.forEach(h -> blocks.add(h.get()));
        return blocks.toArray(Block[]::new);
    }

    private static <T extends Block> Block[] blockArray(Map<NFVoltageTier, DeferredBlock<T>> map) {
        return map.values().stream().map(h -> (Block) h.get()).toArray(Block[]::new);
    }

    private static BlockBehaviour.Properties machineProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5F, 6.0F)
                .sound(SoundType.METAL).requiresCorrectToolForDrops();
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ITEM_BUS_BLOCK_ENTITY.get(), ItemBusBlockEntity::getItemHandler);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, FLUID_HATCH_BLOCK_ENTITY.get(), FluidHatchBlockEntity::getFluidHandler);
    }
}
