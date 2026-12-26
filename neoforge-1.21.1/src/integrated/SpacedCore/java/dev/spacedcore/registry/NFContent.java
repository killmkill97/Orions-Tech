package dev.spacedcore.registry;

import com.mojang.serialization.Codec;
import dev.spacedcore.SpacedCore;
import dev.spacedcore.block.*;
import dev.spacedcore.block.entity.*;
import dev.spacedcore.wire.CopperWireBlock;
import dev.spacedcore.wire.CopperWireBlockEntity;
import dev.spacedcore.wire.TitaniumWireBlock;
import dev.spacedcore.wire.TitaniumWireBlockEntity;
import dev.spacedcore.effect.BleedingEffect;
import dev.spacedcore.fluid.NFGasFluid;
import dev.spacedcore.fluid.NFGasFluidType;
import dev.spacedcore.item.*;
import dev.spacedcore.material.NFMaterial;
import dev.spacedcore.material.MaterialForm;
import dev.spacedcore.menu.*;
import dev.spacedcore.multiblock.PartRole;
import dev.spacedcore.registry.NFWorldgen;
import dev.spacedcore.rocket.*;
import dev.spacedcore.snet.*;
import dev.spacedcore.room.RoomDefinitions;
import dev.spacedcore.space.generation.MoonBiomeSource;
import dev.spacedcore.space.generation.PlanetChunkGenerator;
import dev.spacedcore.worldgen.OreVeinConfiguration;
import dev.spacedcore.worldgen.OreVeinFeature;
import dev.spacedcore.worldgen.OreHost;
import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ColorRGBA;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ArmorItem.Type;
import net.minecraft.world.item.ArmorMaterial.Layer;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.flag.FeatureFlags;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.network.IContainerFactory;

/** Registers the blocks, items, entities, and other content of Spaced Core. */
public final class NFContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SpacedCore.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SpacedCore.MOD_ID);
    private static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, SpacedCore.MOD_ID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, SpacedCore.MOD_ID);
    private static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, SpacedCore.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SpacedCore.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENU_TYPES = DeferredRegister.create(Registries.MENU, SpacedCore.MOD_ID);
    private static final DeferredRegister.DataComponents DATA_COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, SpacedCore.MOD_ID);
    private static final DeferredRegister<net.minecraft.world.item.ArmorMaterial> ARMOR_MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, SpacedCore.MOD_ID);
    private static final DeferredRegister<MobEffect> MOB_EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, SpacedCore.MOD_ID);
    private static final Map<String, GasRegistration> GASES = new LinkedHashMap<>();
    private static final Map<NFMaterial, Map<MaterialForm, DeferredItem<TintedMaterialItem>>> BASIC_METAL_FORMS =
            new EnumMap<>(NFMaterial.class);
    private static final Map<String, DeferredBlock<TintedOreBlock>> ORE_BLOCKS = new LinkedHashMap<>();

    public static final ResourceLocation OBSERVATORY_ID = id("observatory");
    public static final ResourceLocation CELESTIAL_CONTROL_TOWER_ID = id("celestial_control_tower");

    /** Bedrock-level resistance keeps Spaced Core blocks intact during explosions. */
    private static final float EXPLOSION_IMMUNITY = 3_600_000.0F;

    private static BlockBehaviour.Properties pickaxeAndExplosionProof(BlockBehaviour.Properties properties) {
        return properties.requiresCorrectToolForDrops().explosionResistance(EXPLOSION_IMMUNITY);
    }

    private static BlockBehaviour.Properties machine() {
        return pickaxeAndExplosionProof(BlockBehaviour.Properties.of().strength(2.5F, 8F));
    }

    private static BlockBehaviour.Properties glass() {
        return pickaxeAndExplosionProof(BlockBehaviour.Properties.ofFullCopy(Blocks.GLASS).noOcclusion());
    }

    private static BlockBehaviour.Properties terrain(BlockBehaviour.Properties properties) {
        return pickaxeAndExplosionProof(properties);
    }
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, path); }

    public static final DeferredBlock<Block> CREATIVE_ROCKET_ENGINE = BLOCKS.registerSimpleBlock("creative_rocket_engine", machine().noOcclusion());
    public static final DeferredItem<BlockItem> CREATIVE_ROCKET_ENGINE_ITEM = ITEMS.registerSimpleBlockItem("creative_rocket_engine", CREATIVE_ROCKET_ENGINE);
    public static final DeferredBlock<RocketFuelTankBlock> CREATIVE_ROCKET_FUEL_TANK = BLOCKS.registerBlock("creative_rocket_fuel_tank", RocketFuelTankBlock::new, machine().noOcclusion());
    public static final DeferredItem<BlockItem> CREATIVE_ROCKET_FUEL_TANK_ITEM = ITEMS.registerSimpleBlockItem("creative_rocket_fuel_tank", CREATIVE_ROCKET_FUEL_TANK);


    public static final DeferredBlock<Block> ION_DRIVE = BLOCKS.registerSimpleBlock("ion_drive", machine().noOcclusion());
    public static final DeferredItem<BlockItem> ION_DRIVE_ITEM = ITEMS.registerSimpleBlockItem("ion_drive", ION_DRIVE);
    public static final DeferredBlock<Block> ROCKET_ENGINE = BLOCKS.registerSimpleBlock("rocket_engine", machine().noOcclusion());
    public static final DeferredItem<BlockItem> ROCKET_ENGINE_ITEM = ITEMS.registerSimpleBlockItem("rocket_engine", ROCKET_ENGINE);
    public static final DeferredBlock<RocketCargoBayBlock> ROCKET_CARGO_BAY = BLOCKS.registerBlock("rocket_cargo_bay", RocketCargoBayBlock::new, machine());
    public static final DeferredItem<BlockItem> ROCKET_CARGO_BAY_ITEM = ITEMS.registerSimpleBlockItem("rocket_cargo_bay", ROCKET_CARGO_BAY);
    public static final DeferredBlock<RocketFuelTankBlock> ROCKET_OXIDIZER_TANK = BLOCKS.registerBlock("rocket_oxidizer_tank", RocketFuelTankBlock::new, machine().noOcclusion());
    public static final DeferredItem<BlockItem> ROCKET_OXIDIZER_TANK_ITEM = ITEMS.registerSimpleBlockItem("rocket_oxidizer_tank", ROCKET_OXIDIZER_TANK);
    public static final DeferredBlock<RocketFuelTankBlock> ROCKET_FUEL_TANK = BLOCKS.registerBlock("rocket_fuel_tank", RocketFuelTankBlock::new, machine().noOcclusion());
    public static final DeferredItem<BlockItem> ROCKET_FUEL_TANK_ITEM = ITEMS.registerSimpleBlockItem("rocket_fuel_tank", ROCKET_FUEL_TANK);
    public static final DeferredBlock<Block> LAUNCH_PAD = BLOCKS.registerSimpleBlock("launch_pad", machine());
    public static final DeferredItem<BlockItem> LAUNCH_PAD_ITEM = ITEMS.registerSimpleBlockItem("launch_pad", LAUNCH_PAD);
    /** Translucent construction frame used by the rocket pad's vertical frame scan. */
    public static final DeferredBlock<Block> SPACE_STRUCTURE_BLOCK = BLOCKS.registerBlock("space_structure_block",
            properties -> new HalfTransparentBlock(properties) {}, machine().noOcclusion());
    public static final DeferredItem<BlockItem> SPACE_STRUCTURE_BLOCK_ITEM = ITEMS.registerSimpleBlockItem("space_structure_block", SPACE_STRUCTURE_BLOCK);
    public static final DeferredBlock<SNetWire> S_NET_WIRE = BLOCKS.registerBlock("s_net_wire", SNetWire::new, machine().noOcclusion());
    public static final DeferredItem<BlockItem> S_NET_WIRE_ITEM = ITEMS.registerSimpleBlockItem("s_net_wire", S_NET_WIRE);
    public static final DeferredBlock<SNetHatch> SNET_HATCH = BLOCKS.registerBlock("snet_hatch", SNetHatch::new, machine());
    public static final DeferredItem<BlockItem> SNET_HATCH_ITEM = ITEMS.registerSimpleBlockItem("snet_hatch", SNET_HATCH);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SNetHatch.Entity>> SNET_HATCH_ENTITY =
            BLOCK_ENTITY_TYPES.register("snet_hatch", () -> BlockEntityType.Builder.of(SNetHatch.Entity::new, SNET_HATCH.get()).build(null));
    public static final DeferredBlock<MissionStationBlock> LOGISTICS_STATION = BLOCKS.registerBlock("automatic_planetary_logistics_station", MissionStationBlock::new, machine());
    public static final DeferredItem<BlockItem> LOGISTICS_STATION_ITEM = ITEMS.registerSimpleBlockItem("automatic_planetary_logistics_station", LOGISTICS_STATION);
    public static final DeferredBlock<MissionStationBlock> AUTO_MISSION_STATION = BLOCKS.registerBlock("automatic_asteroid_mission_station", MissionStationBlock::new, machine());
    public static final DeferredItem<BlockItem> AUTO_MISSION_STATION_ITEM = ITEMS.registerSimpleBlockItem("automatic_asteroid_mission_station", AUTO_MISSION_STATION);
    public static final DeferredBlock<Block> INTERSTELLAR_MINING_DRILL = BLOCKS.registerSimpleBlock("interstellar_mining_drill", machine());
    public static final DeferredItem<BlockItem> INTERSTELLAR_MINING_DRILL_ITEM =
            ITEMS.registerSimpleBlockItem("interstellar_mining_drill", INTERSTELLAR_MINING_DRILL);
    public static final DeferredBlock<Block> SPACE_CASING = BLOCKS.registerSimpleBlock("space_casing", machine());
    public static final DeferredItem<BlockItem> SPACE_CASING_ITEM = ITEMS.registerSimpleBlockItem("space_casing", SPACE_CASING);
    public static final DeferredBlock<TransparentBlock> SPACE_GLASS = BLOCKS.registerBlock("space_glass", TransparentBlock::new, glass());
    public static final DeferredItem<BlockItem> SPACE_GLASS_ITEM = ITEMS.registerSimpleBlockItem("space_glass", SPACE_GLASS);
    public static final DeferredBlock<RoomControllerBlock> SPACE_BASE_CONTROLLER = BLOCKS.registerBlock("space_base_controller", p -> new RoomControllerBlock(p, RoomDefinitions.SPACE_BASE_ID), machine());
    public static final DeferredItem<BlockItem> SPACE_BASE_CONTROLLER_ITEM = ITEMS.registerSimpleBlockItem("space_base_controller", SPACE_BASE_CONTROLLER);
    public static final DeferredBlock<RocketAssemblerBlock> ROCKET_ASSEMBLER = BLOCKS.registerBlock("rocket_assembler", RocketAssemblerBlock::new, machine());
    public static final DeferredItem<BlockItem> ROCKET_ASSEMBLER_ITEM = ITEMS.registerSimpleBlockItem("rocket_assembler", ROCKET_ASSEMBLER);
    public static final DeferredBlock<RocketFacilityBlock> ROCKET_OXIDIZER_LOADER = BLOCKS.registerBlock("rocket_oxidizer_loader", RocketFacilityBlock::new, machine());
    public static final DeferredItem<BlockItem> ROCKET_OXIDIZER_LOADER_ITEM = ITEMS.registerSimpleBlockItem("rocket_oxidizer_loader", ROCKET_OXIDIZER_LOADER);
    public static final DeferredBlock<RocketFacilityBlock> ROCKET_FUEL_LOADER = BLOCKS.registerBlock("rocket_fuel_loader", RocketFacilityBlock::new, machine());
    public static final DeferredItem<BlockItem> ROCKET_FUEL_LOADER_ITEM = ITEMS.registerSimpleBlockItem("rocket_fuel_loader", ROCKET_FUEL_LOADER);
    public static final java.util.Map<dev.oriontech.neoforge.machine.PowerTier, DeferredBlock<RocketFacilityBlock>> ENERGY_LOADERS =
            new java.util.EnumMap<>(dev.oriontech.neoforge.machine.PowerTier.class);
    private static final java.util.List<DeferredBlock<RocketFacilityBlock>> ALL_ENERGY_LOADERS = new java.util.ArrayList<>();
    static {
        for (var tier : dev.oriontech.neoforge.machine.PowerTier.values()) {
            String base = tier.name().toLowerCase(java.util.Locale.ROOT) + "_rocket_energy_loader";
            for (int amps : java.util.List.of(2, 4, 8, 16)) {
                // Preserve both the registry IDs and the tier lookup for existing 4A loaders.
                String id = amps == 4 ? base : base + "_" + amps + "a";
                var loader = BLOCKS.registerBlock(id, props -> new RocketFacilityBlock(props, tier, amps), machine());
                ITEMS.registerSimpleBlockItem(id, loader);
                ALL_ENERGY_LOADERS.add(loader);
                if (amps == 4) ENERGY_LOADERS.put(tier, loader);
            }
        }
    }
    public static final DeferredBlock<RocketFacilityBlock> ROCKET_FLUID_LOADER = BLOCKS.registerBlock("rocket_fluid_loader", RocketFacilityBlock::new, machine());
    public static final DeferredItem<BlockItem> ROCKET_FLUID_LOADER_ITEM = ITEMS.registerSimpleBlockItem("rocket_fluid_loader", ROCKET_FLUID_LOADER);
    public static final DeferredBlock<RocketItemLoaderBlock> ROCKET_ITEM_LOADER = BLOCKS.registerBlock("rocket_item_loader", RocketItemLoaderBlock::new, machine());
    public static final DeferredItem<BlockItem> ROCKET_ITEM_LOADER_ITEM = ITEMS.registerSimpleBlockItem("rocket_item_loader", ROCKET_ITEM_LOADER);
    public static final DeferredBlock<GuidanceComputerBlock> GUIDANCE_COMPUTER = BLOCKS.registerBlock("guidance_computer", GuidanceComputerBlock::new, machine());
    public static final DeferredItem<BlockItem> GUIDANCE_COMPUTER_ITEM = ITEMS.registerSimpleBlockItem("guidance_computer", GUIDANCE_COMPUTER);
    public static final DeferredBlock<Block> ROCKET_SEAT = BLOCKS.registerSimpleBlock("rocket_seat", machine());
    public static final DeferredItem<BlockItem> ROCKET_SEAT_ITEM = ITEMS.registerSimpleBlockItem("rocket_seat", ROCKET_SEAT);

    /** FE-only single machines; all variants share a 16,384 FE buffer and have no voltage tiers. */
    /** Fixed-output FE generators (64/256/1024 FE/t respectively). */
    public static final DeferredBlock<CopperWireBlock> COPPER_WIRE = BLOCKS.registerBlock("copper_wire", CopperWireBlock::new, machine().noOcclusion());
    public static final DeferredItem<BlockItem> COPPER_WIRE_ITEM = ITEMS.registerSimpleBlockItem("copper_wire", COPPER_WIRE);
    public static final DeferredBlock<TitaniumWireBlock> TITANIUM_WIRE = BLOCKS.registerBlock("titanium_wire", TitaniumWireBlock::new, machine().noOcclusion());
    public static final DeferredItem<BlockItem> TITANIUM_WIRE_ITEM = ITEMS.registerSimpleBlockItem("titanium_wire", TITANIUM_WIRE);
    /** Creative-only infinite FE source. It never stores or consumes energy. */
    public static final DeferredBlock<CreativePowerBlock> CREATIVE_POWER = BLOCKS.registerBlock("creative_power", CreativePowerBlock::new, machine());
    public static final DeferredItem<BlockItem> CREATIVE_POWER_ITEM = ITEMS.registerSimpleBlockItem("creative_power", CREATIVE_POWER);

    public static final DeferredHolder<MobEffect, MobEffect> BLEEDING = MOB_EFFECTS.register("bleeding", BleedingEffect::new);
    public static final DeferredItem<Item> NBB_ALLOY_INGOT = ITEMS.registerSimpleItem("nbb_alloy_ingot");
    public static final DeferredItem<RocketLinkerItem> ROCKET_LINKER = ITEMS.register("rocket_linker", () -> new RocketLinkerItem(new Item.Properties()));
    public static final DeferredItem<ObservationSatelliteItem> OBSERVATION_SATELLITE = ITEMS.register("observation_satellite", () -> new ObservationSatelliteItem(new Item.Properties()));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SimpleFluidContent>> SPACE_SUIT_OXYGEN = DATA_COMPONENTS.registerComponentType("space_suit_oxygen", b -> b.persistent(SimpleFluidContent.CODEC).networkSynchronized(SimpleFluidContent.STREAM_CODEC));
    public static final DeferredHolder<net.minecraft.world.item.ArmorMaterial, net.minecraft.world.item.ArmorMaterial> SPACE_SUIT_MATERIAL = ARMOR_MATERIALS.register("space_suit", () -> new net.minecraft.world.item.ArmorMaterial(Map.of(Type.HELMET, 2, Type.CHESTPLATE, 6, Type.LEGGINGS, 5, Type.BOOTS, 2), 15, SoundEvents.ARMOR_EQUIP_IRON, () -> Ingredient.of(Items.IRON_INGOT), List.of(new Layer(id("space_suit"))), 0, 0));
    public static final DeferredHolder<net.minecraft.world.item.ArmorMaterial, net.minecraft.world.item.ArmorMaterial> LUNAR_SPACE_SUIT_MATERIAL = ARMOR_MATERIALS.register("lunar_space_suit", () -> new net.minecraft.world.item.ArmorMaterial(Map.of(Type.HELMET, 5, Type.CHESTPLATE, 12, Type.LEGGINGS, 9, Type.BOOTS, 5), 15, SoundEvents.ARMOR_EQUIP_IRON, () -> Ingredient.of(Items.IRON_INGOT), List.of(new Layer(id("lunar_space_suit"))), 4.5F, 0.2F));
    public static final DeferredItem<SpaceSuitItem> SPACE_SUIT_HELMET = ITEMS.register("space_suit_helmet", () -> new SpaceSuitItem(SPACE_SUIT_MATERIAL, Type.HELMET, new Item.Properties()));
    public static final DeferredItem<SpaceSuitItem> SPACE_SUIT_CHEST_PLATE = ITEMS.register("space_suit_chest_plate", () -> new SpaceSuitItem(SPACE_SUIT_MATERIAL, Type.CHESTPLATE, new Item.Properties()));
    public static final DeferredItem<SpaceSuitItem> SPACE_SUIT_LEGGINGS = ITEMS.register("space_suit_legging", () -> new SpaceSuitItem(SPACE_SUIT_MATERIAL, Type.LEGGINGS, new Item.Properties()));
    public static final DeferredItem<SpaceSuitItem> SPACE_SUIT_BOOTS = ITEMS.register("space_suit_boots", () -> new SpaceSuitItem(SPACE_SUIT_MATERIAL, Type.BOOTS, new Item.Properties()));
    public static final DeferredItem<SpaceSuitItem> LUNAR_SPACE_SUIT_HELMET = ITEMS.register("lunar_space_suit_helmet", () -> new SpaceSuitItem(LUNAR_SPACE_SUIT_MATERIAL, Type.HELMET, new Item.Properties()));
    public static final DeferredItem<SpaceSuitItem> LUNAR_SPACE_SUIT_CHEST_PLATE = ITEMS.register("lunar_space_suit_chest_plate", () -> new SpaceSuitItem(LUNAR_SPACE_SUIT_MATERIAL, Type.CHESTPLATE, new Item.Properties(), SpaceSuitItem.OXYGEN_CAPACITY * 3 / 2));
    public static final DeferredItem<SpaceSuitItem> LUNAR_SPACE_SUIT_LEGGINGS = ITEMS.register("lunar_space_suit_legging", () -> new SpaceSuitItem(LUNAR_SPACE_SUIT_MATERIAL, Type.LEGGINGS, new Item.Properties()));
    public static final DeferredItem<SpaceSuitItem> LUNAR_SPACE_SUIT_BOOTS = ITEMS.register("lunar_space_suit_boots", () -> new SpaceSuitItem(LUNAR_SPACE_SUIT_MATERIAL, Type.BOOTS, new Item.Properties()));

    public static final DeferredBlock<FluidTankBlock> FLUID_TANK = BLOCKS.registerBlock("space_fluid_tank", FluidTankBlock::new, machine());
    public static final DeferredItem<BlockItem> FLUID_TANK_ITEM = ITEMS.registerSimpleBlockItem("space_fluid_tank", FLUID_TANK);
    public static final DeferredBlock<CreativeFluidTankBlock> CREATIVE_FLUID_TANK = BLOCKS.registerBlock("space_creative_fluid_tank", CreativeFluidTankBlock::new, machine().noOcclusion());
    public static final DeferredItem<BlockItem> CREATIVE_FLUID_TANK_ITEM = ITEMS.registerSimpleBlockItem("space_creative_fluid_tank", CREATIVE_FLUID_TANK);
    public static final DeferredBlock<ObservatoryBlock> OBSERVATORY = BLOCKS.registerBlock("observatory", ObservatoryBlock::new, machine());
    public static final DeferredItem<BlockItem> OBSERVATORY_ITEM = ITEMS.registerSimpleBlockItem("observatory", OBSERVATORY);
    public static final DeferredBlock<Block> ASTRONOMICAL_CASING = BLOCKS.registerSimpleBlock("astronomical_casing", machine());
    public static final DeferredItem<BlockItem> ASTRONOMICAL_CASING_ITEM = ITEMS.registerSimpleBlockItem("astronomical_casing", ASTRONOMICAL_CASING);
    public static final DeferredBlock<TransparentBlock> ASTRONOMICAL_GLASS = BLOCKS.registerBlock("astronomical_glass", TransparentBlock::new, glass());
    public static final DeferredItem<BlockItem> ASTRONOMICAL_GLASS_ITEM = ITEMS.registerSimpleBlockItem("astronomical_glass", ASTRONOMICAL_GLASS);
    public static final DeferredBlock<Block> CELESTIAL_MECHANISM = BLOCKS.registerSimpleBlock("celestial_mechanism", machine());
    public static final DeferredItem<BlockItem> CELESTIAL_MECHANISM_ITEM = ITEMS.registerSimpleBlockItem("celestial_mechanism", CELESTIAL_MECHANISM);
    public static final DeferredBlock<ObservatoryBlock> CELESTIAL_CONTROL_TOWER = BLOCKS.registerBlock("celestial_control_tower", p -> new ObservatoryBlock(p, ObservatoryBlock.Kind.CELESTIAL_CONTROL_TOWER), machine());
    public static final DeferredItem<BlockItem> CELESTIAL_CONTROL_TOWER_ITEM = ITEMS.registerSimpleBlockItem("celestial_control_tower", CELESTIAL_CONTROL_TOWER);
    public static final DeferredBlock<ObservatoryBlock> SPACE_CENTER_CONTROLLER = BLOCKS.registerBlock("space_center_controller", p -> new ObservatoryBlock(p, ObservatoryBlock.Kind.SPACE_CENTER), machine());
    public static final DeferredItem<BlockItem> SPACE_CENTER_CONTROLLER_ITEM = ITEMS.registerSimpleBlockItem("space_center_controller", SPACE_CENTER_CONTROLLER);
    public static final DeferredBlock<Block> SPACE_CENTER_CASING = BLOCKS.registerSimpleBlock("space_center_casing", machine());
    public static final DeferredItem<BlockItem> SPACE_CENTER_CASING_ITEM = ITEMS.registerSimpleBlockItem("space_center_casing", SPACE_CENTER_CASING);
    public static final DeferredBlock<ObservatoryBlock> GROUND_LOGISTICS_CENTER_CONTROLLER = BLOCKS.registerBlock("ground_logistics_center_controller", p -> new ObservatoryBlock(p, ObservatoryBlock.Kind.GROUND_LOGISTICS), machine());
    public static final DeferredItem<BlockItem> GROUND_LOGISTICS_CENTER_CONTROLLER_ITEM = ITEMS.registerSimpleBlockItem("ground_logistics_center_controller", GROUND_LOGISTICS_CENTER_CONTROLLER);
    public static final DeferredBlock<Block> GROUND_LOGISTICS_CASING = BLOCKS.registerSimpleBlock("ground_logistics_casing", machine());
    public static final DeferredItem<BlockItem> GROUND_LOGISTICS_CASING_ITEM = ITEMS.registerSimpleBlockItem("ground_logistics_casing", GROUND_LOGISTICS_CASING);
    public static final DeferredBlock<Block> PLANETARY_REGOLITH = BLOCKS.registerSimpleBlock("planetary_regolith", terrain(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).mapColor(MapColor.COLOR_GRAY).strength(1.3F, 5F)));
    public static final DeferredItem<BlockItem> PLANETARY_REGOLITH_ITEM = ITEMS.registerSimpleBlockItem("planetary_regolith", PLANETARY_REGOLITH);
    public static final DeferredBlock<Block> MARS_ROCK = BLOCKS.registerSimpleBlock("mars_rock", terrain(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).mapColor(MapColor.COLOR_RED).strength(1.5F, 6F)));
    public static final DeferredItem<BlockItem> MARS_ROCK_ITEM = ITEMS.registerSimpleBlockItem("mars_rock", MARS_ROCK);
    public static final DeferredBlock<Block> MARS_DIRT = BLOCKS.registerSimpleBlock("mars_dirt", BlockBehaviour.Properties.ofFullCopy(Blocks.DIRT).mapColor(MapColor.COLOR_RED).strength(0.75F, 0.75F));
    public static final DeferredItem<BlockItem> MARS_DIRT_ITEM = ITEMS.registerSimpleBlockItem("mars_dirt", MARS_DIRT);
    public static final DeferredBlock<GrassBlock> MARS_GRASS = BLOCKS.registerBlock("mars_grass", GrassBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.GRASS_BLOCK).mapColor(MapColor.COLOR_RED).strength(0.9F, 0.9F));
    public static final DeferredItem<BlockItem> MARS_GRASS_ITEM = ITEMS.registerSimpleBlockItem("mars_grass", MARS_GRASS);
    public static final DeferredBlock<ColoredFallingBlock> MARS_RED_SAND = BLOCKS.registerBlock("mars_red_sand", properties -> new ColoredFallingBlock(new ColorRGBA(0xA26B4B), properties), BlockBehaviour.Properties.ofFullCopy(Blocks.RED_SAND).mapColor(MapColor.COLOR_ORANGE).strength(0.75F, 0.75F));
    public static final DeferredItem<BlockItem> MARS_RED_SAND_ITEM = ITEMS.registerSimpleBlockItem("mars_red_sand", MARS_RED_SAND);
    public static final DeferredBlock<Block> MOON_ROCK = BLOCKS.registerSimpleBlock("moon_rock", terrain(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).mapColor(MapColor.COLOR_GRAY).strength(1.5F, 6F)));
    public static final DeferredItem<BlockItem> MOON_ROCK_ITEM = ITEMS.registerSimpleBlockItem("moon_rock", MOON_ROCK);
    public static final DeferredBlock<Block> ANCIENT_MOON_ROCK = BLOCKS.registerSimpleBlock("ancient_moon_rock", terrain(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).mapColor(MapColor.COLOR_GRAY).strength(1.7F, 6F)));
    public static final DeferredItem<BlockItem> ANCIENT_MOON_ROCK_ITEM = ITEMS.registerSimpleBlockItem("ancient_moon_rock", ANCIENT_MOON_ROCK);
    public static final DeferredBlock<Block> MOON_SAND = BLOCKS.registerSimpleBlock("moon_sand", terrain(BlockBehaviour.Properties.ofFullCopy(Blocks.SAND).mapColor(MapColor.COLOR_LIGHT_GRAY)));
    public static final DeferredItem<BlockItem> MOON_SAND_ITEM = ITEMS.registerSimpleBlockItem("moon_sand", MOON_SAND);
    public static final DeferredBlock<MoonFungusBlock> MOON_FUNGUS = BLOCKS.registerBlock("moon_fungus", MoonFungusBlock::new, BlockBehaviour.Properties.of().noCollission().randomTicks().instabreak().sound(SoundType.CROP));
    public static final DeferredItem<ItemNameBlockItem> MOON_FUNGUS_ITEM = ITEMS.register("moon_fungus", () -> new ItemNameBlockItem(MOON_FUNGUS.get(), new Item.Properties().food(new FoodProperties.Builder().nutrition(8).saturationModifier(0.625F).build())));
    public static final DeferredBlock<RecipeWorkbenchBlock> RECIPE_WORKBENCH = BLOCKS.registerBlock("recipe_workbench", RecipeWorkbenchBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.CRAFTING_TABLE));
    public static final DeferredItem<BlockItem> RECIPE_WORKBENCH_ITEM = ITEMS.registerSimpleBlockItem("recipe_workbench", RECIPE_WORKBENCH);
    public static final DeferredBlock<RoomBridgeBlock> BRIDGE_ITEM_BUS = BLOCKS.registerBlock("bridge_item_bus", p -> new RoomBridgeBlock(p, RoomBridgeBlock.Kind.ITEM, dev.spacedcore.voltage.NFVoltageTier.LV), machine());
    public static final DeferredBlock<RoomBridgeBlock> BRIDGE_FLUID_HATCH = BLOCKS.registerBlock("bridge_fluid_hatch", p -> new RoomBridgeBlock(p, RoomBridgeBlock.Kind.FLUID, dev.spacedcore.voltage.NFVoltageTier.LV), machine());
    public static final DeferredBlock<RoomBridgeBlock> BRIDGE_ENERGY_HATCH = BLOCKS.registerBlock("bridge_energy_hatch", p -> new RoomBridgeBlock(p, RoomBridgeBlock.Kind.ENERGY, dev.spacedcore.voltage.NFVoltageTier.LV), machine());
    public static final DeferredItem<BlockItem> BRIDGE_ITEM_BUS_ITEM = ITEMS.registerSimpleBlockItem("bridge_item_bus", BRIDGE_ITEM_BUS);
    public static final DeferredItem<BlockItem> BRIDGE_FLUID_HATCH_ITEM = ITEMS.registerSimpleBlockItem("bridge_fluid_hatch", BRIDGE_FLUID_HATCH);
    public static final DeferredItem<BlockItem> BRIDGE_ENERGY_HATCH_ITEM = ITEMS.registerSimpleBlockItem("bridge_energy_hatch", BRIDGE_ENERGY_HATCH);
    public static final DeferredBlock<EnergyInputHatchBlock> ENERGY_INPUT_HATCH = BLOCKS.registerBlock("space_energy_input_hatch", p -> new EnergyInputHatchBlock(p, dev.spacedcore.voltage.NFVoltageTier.LV), machine());
    public static final DeferredItem<BlockItem> ENERGY_INPUT_HATCH_ITEM = ITEMS.registerSimpleBlockItem("space_energy_input_hatch", ENERGY_INPUT_HATCH);
    public static final DeferredBlock<FluidHatchBlock> FLUID_HATCH = BLOCKS.registerBlock("space_fluid_hatch", p -> new FluidHatchBlock(p, dev.spacedcore.voltage.NFVoltageTier.LV, PartRole.FLUID_INPUT), machine());
    public static final DeferredItem<BlockItem> FLUID_HATCH_ITEM = ITEMS.registerSimpleBlockItem("space_fluid_hatch", FLUID_HATCH);
    /** Steel and titanium fluid pipes use fixed material throughput, independent of FE voltage tiers. */
    public static final DeferredBlock<FluidPipeBlock> FLUID_PIPE_LV = BLOCKS.registerBlock("fluid_pipe_lv", p -> new FluidPipeBlock(p, NFMaterial.STEEL, FluidPipeBlock.STEEL_TRANSFER_MB_PER_TICK), machine().noOcclusion());
    public static final DeferredItem<BlockItem> FLUID_PIPE_LV_ITEM = ITEMS.registerSimpleBlockItem("fluid_pipe_lv", FLUID_PIPE_LV);
    public static final DeferredBlock<FluidPipeBlock> FLUID_PIPE_TITANIUM = BLOCKS.registerBlock("fluid_pipe_titanium", p -> new FluidPipeBlock(p, NFMaterial.TITANIUM, FluidPipeBlock.TITANIUM_TRANSFER_MB_PER_TICK), machine().noOcclusion());
    public static final DeferredItem<BlockItem> FLUID_PIPE_TITANIUM_ITEM = ITEMS.registerSimpleBlockItem("fluid_pipe_titanium", FLUID_PIPE_TITANIUM);
    public static final DeferredBlock<ItemBusBlock> DATA_HATCH = BLOCKS.registerBlock("data_hatch", p -> new ItemBusBlock(p, dev.spacedcore.voltage.NFVoltageTier.LV, PartRole.DATA_INPUT, 1, 1), machine());
    public static final DeferredItem<BlockItem> DATA_HATCH_ITEM = ITEMS.registerSimpleBlockItem("data_hatch", DATA_HATCH);

    // Internal life-support fluid; the player-facing oxygen bucket is not registered.
    public static final GasRegistration OXYGEN_GAS = registerGas("space_oxygen", 0xFF8EDBFF, 90, false);
    public static final GasRegistration ROCKET_FUEL = registerGas("rp_1", 0xFF83C9B3, 300);

    /** General-purpose data stick retained for compatibility with the catalog UI. */
    /** Data stick used by satellite download and observatory analysis. */
    public static final DeferredItem<AstronomicalDataStickItem> ASTRONOMICAL_DATA_STICK = ITEMS.register("astronomical_data_stick", () -> new AstronomicalDataStickItem(new Item.Properties()));

    public static final DeferredHolder<EntityType<?>, EntityType<RocketEntity>> ROCKET_ENTITY = ENTITY_TYPES.register("rocket", () -> EntityType.Builder.<RocketEntity>of(RocketEntity::new, MobCategory.MISC).sized(1, 1).fireImmune().clientTrackingRange(16).updateInterval(1).build(SpacedCore.MOD_ID + ":rocket"));
    /** Physical catalog bodies used by the void world, not a skybox overlay. */
    public static final DeferredHolder<EntityType<?>, EntityType<dev.spacedcore.space.CelestialBodyEntity>> CELESTIAL_BODY = ENTITY_TYPES.register("celestial_body", () -> EntityType.Builder.<dev.spacedcore.space.CelestialBodyEntity>of(dev.spacedcore.space.CelestialBodyEntity::new, MobCategory.MISC).sized(1.0F, 1.0F).fireImmune().clientTrackingRange(32_768).updateInterval(20).build(SpacedCore.MOD_ID + ":celestial_body"));


    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MissionStation>> MISSION_STATION_ENTITY =
            BLOCK_ENTITY_TYPES.register("automatic_asteroid_mission_station", () -> BlockEntityType.Builder.of(MissionStation::new, AUTO_MISSION_STATION.get(), LOGISTICS_STATION.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RocketFacilityBlockEntity>> ROCKET_FACILITY_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register("rocket_facility", () -> BlockEntityType.Builder.of(RocketFacilityBlockEntity::create,
                    java.util.stream.Stream.concat(java.util.stream.Stream.of(ROCKET_ASSEMBLER.get(), ROCKET_FUEL_LOADER.get(), ROCKET_OXIDIZER_LOADER.get(), ROCKET_FLUID_LOADER.get()),
                            ALL_ENERGY_LOADERS.stream().map(DeferredBlock::get)).toArray(net.minecraft.world.level.block.Block[]::new)).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RocketCargoBayBlockEntity>> ROCKET_CARGO_BAY_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register("rocket_cargo_bay", () -> BlockEntityType.Builder.of(RocketCargoBayBlockEntity::new, ROCKET_CARGO_BAY.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RocketFuelTankBlockEntity>> ROCKET_FUEL_TANK_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register("rocket_fuel_tank", () -> BlockEntityType.Builder.of(RocketFuelTankBlockEntity::new, ROCKET_FUEL_TANK.get(), ROCKET_OXIDIZER_TANK.get(), CREATIVE_ROCKET_FUEL_TANK.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GuidanceComputerBlockEntity>> GUIDANCE_COMPUTER_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register("guidance_computer", () -> BlockEntityType.Builder.of(GuidanceComputerBlockEntity::new, GUIDANCE_COMPUTER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RocketItemLoaderBlockEntity>> ROCKET_ITEM_LOADER_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register("rocket_item_loader", () -> BlockEntityType.Builder.of(RocketItemLoaderBlockEntity::new, ROCKET_ITEM_LOADER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ItemBusBlockEntity>> ITEM_BUS_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register("space_item_bus", () -> BlockEntityType.Builder.of(ItemBusBlockEntity::new, DATA_HATCH.get(), BRIDGE_ITEM_BUS.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluidHatchBlockEntity>> FLUID_HATCH_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register("space_fluid_hatch", () -> BlockEntityType.Builder.of(FluidHatchBlockEntity::new, FLUID_HATCH.get(), BRIDGE_FLUID_HATCH.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluidPipeBlockEntity>> FLUID_PIPE_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register("fluid_pipe", () -> BlockEntityType.Builder.of(FluidPipeBlockEntity::new, FLUID_PIPE_LV.get(), FLUID_PIPE_TITANIUM.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluidTankBlockEntity>> FLUID_TANK_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register("space_fluid_tank", () -> BlockEntityType.Builder.of(FluidTankBlockEntity::new, FLUID_TANK.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CreativeFluidTankBlockEntity>> CREATIVE_FLUID_TANK_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register("space_creative_fluid_tank", () -> BlockEntityType.Builder.of(CreativeFluidTankBlockEntity::new, CREATIVE_FLUID_TANK.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EnergyInputHatchBlockEntity>> ENERGY_INPUT_HATCH_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register("space_energy_input_hatch", () -> BlockEntityType.Builder.of(EnergyInputHatchBlockEntity::new, ENERGY_INPUT_HATCH.get(), BRIDGE_ENERGY_HATCH.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RoomControllerBlockEntity>> ROOM_CONTROLLER_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register("room_controller", () -> BlockEntityType.Builder.of(RoomControllerBlockEntity::new, SPACE_BASE_CONTROLLER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ObservatoryBlockEntity>> OBSERVATORY_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register("observatory", () -> BlockEntityType.Builder.of(ObservatoryBlockEntity::new, OBSERVATORY.get(), CELESTIAL_CONTROL_TOWER.get(), SPACE_CENTER_CONTROLLER.get(), GROUND_LOGISTICS_CENTER_CONTROLLER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CopperWireBlockEntity>> COPPER_WIRE_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register("copper_wire", () -> BlockEntityType.Builder.of(CopperWireBlockEntity::new, COPPER_WIRE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TitaniumWireBlockEntity>> TITANIUM_WIRE_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register("titanium_wire", () -> BlockEntityType.Builder.of(TitaniumWireBlockEntity::new, TITANIUM_WIRE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CreativePowerBlockEntity>> CREATIVE_POWER_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register("creative_power", () -> BlockEntityType.Builder.of(CreativePowerBlockEntity::new, CREATIVE_POWER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RecipeWorkbenchBlockEntity>> RECIPE_WORKBENCH_BLOCK_ENTITY = BLOCK_ENTITY_TYPES.register("recipe_workbench", () -> BlockEntityType.Builder.of(RecipeWorkbenchBlockEntity::new, RECIPE_WORKBENCH.get()).build(null));

    public static final DeferredHolder<MenuType<?>, MenuType<MissionMenu>> MISSION_MENU =
            MENU_TYPES.register("automatic_asteroid_mission_station", () -> new MenuType<>(MissionMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<RocketFacilityMenu>> ROCKET_FACILITY_MENU = MENU_TYPES.register("rocket_facility", () -> new MenuType<>(RocketFacilityMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<RocketFluidLoaderMenu>> ROCKET_FLUID_LOADER_MENU = MENU_TYPES.register("rocket_fluid_loader", () -> new MenuType<>(RocketFluidLoaderMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<RocketMenu>> ROCKET_MENU = MENU_TYPES.register("rocket", () -> new MenuType<>((IContainerFactory<RocketMenu>) RocketMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<RocketItemLoaderMenu>> ROCKET_ITEM_LOADER_MENU = MENU_TYPES.register("rocket_item_loader", () -> new MenuType<>((IContainerFactory<RocketItemLoaderMenu>) RocketItemLoaderMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<ItemBusMenu>> ITEM_BUS_MENU = MENU_TYPES.register("space_item_bus", () -> new MenuType<>((IContainerFactory<ItemBusMenu>) ItemBusMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<FluidHatchMenu>> FLUID_HATCH_MENU = MENU_TYPES.register("space_fluid_hatch", () -> new MenuType<>((IContainerFactory<FluidHatchMenu>) FluidHatchMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<FluidTankMenu>> FLUID_TANK_MENU = MENU_TYPES.register("space_fluid_tank", () -> new MenuType<>((IContainerFactory<FluidTankMenu>) FluidTankMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<CreativeFluidTankMenu>> CREATIVE_FLUID_TANK_MENU = MENU_TYPES.register("space_creative_fluid_tank", () -> new MenuType<>((IContainerFactory<CreativeFluidTankMenu>) CreativeFluidTankMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<EnergyInputHatchMenu>> ENERGY_INPUT_HATCH_MENU = MENU_TYPES.register("space_energy_input_hatch", () -> new MenuType<>((IContainerFactory<EnergyInputHatchMenu>) EnergyInputHatchMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<ObservatoryMenu>> OBSERVATORY_MENU = MENU_TYPES.register("observatory",
            () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(ObservatoryMenu::new));
    public static final DeferredHolder<MenuType<?>, MenuType<RecipeWorkbenchMenu>> RECIPE_WORKBENCH_MENU = MENU_TYPES.register("recipe_workbench", () -> new MenuType<>((IContainerFactory<RecipeWorkbenchMenu>) RecipeWorkbenchMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static boolean isRocketEngine(BlockState state) {
        return state.is(ION_DRIVE.get()) || state.is(ROCKET_ENGINE.get()) || state.is(CREATIVE_ROCKET_ENGINE.get());
    }

    public static boolean isRocketTank(BlockState state) {
        return state.getBlock() instanceof RocketFuelTankBlock;
    }

    public static void addCreativeItems(CreativeModeTab.Output output) {
        output.accept(ROCKET_LINKER);
        output.accept(OBSERVATION_SATELLITE);
        output.accept(MOON_FUNGUS_ITEM);
        output.accept(RECIPE_WORKBENCH_ITEM);
        output.accept(ASTRONOMICAL_DATA_STICK);
        output.accept(COPPER_WIRE);
        output.accept(TITANIUM_WIRE);
        output.accept(CREATIVE_POWER);
        output.accept(ROCKET_ENGINE);
        output.accept(ION_DRIVE);
        output.accept(ROCKET_FUEL_TANK);
        output.accept(ROCKET_OXIDIZER_TANK);
        output.accept(CREATIVE_ROCKET_ENGINE);
        output.accept(CREATIVE_ROCKET_FUEL_TANK);
        output.accept(ROCKET_CARGO_BAY);
        output.accept(ROCKET_SEAT);
        output.accept(LAUNCH_PAD);
        output.accept(SPACE_STRUCTURE_BLOCK);
        output.accept(GUIDANCE_COMPUTER);
        output.accept(ROCKET_ASSEMBLER);
        output.accept(ROCKET_FUEL_LOADER);
        output.accept(ROCKET_OXIDIZER_LOADER);
        output.accept(ROCKET_FLUID_LOADER);
        ALL_ENERGY_LOADERS.forEach(loader -> output.accept(loader.get()));
        output.accept(ROCKET_ITEM_LOADER);
        output.accept(SPACE_CASING);
        output.accept(INTERSTELLAR_MINING_DRILL);
        output.accept(S_NET_WIRE);
        output.accept(SNET_HATCH);
        output.accept(AUTO_MISSION_STATION);
        output.accept(LOGISTICS_STATION);
        output.accept(SPACE_GLASS);
        output.accept(SPACE_BASE_CONTROLLER);
        output.accept(NBB_ALLOY_INGOT);
        output.accept(SPACE_CENTER_CONTROLLER);
        output.accept(SPACE_CENTER_CASING);
        output.accept(GROUND_LOGISTICS_CENTER_CONTROLLER);
        output.accept(GROUND_LOGISTICS_CASING);
        output.accept(BRIDGE_ITEM_BUS);
        output.accept(BRIDGE_FLUID_HATCH);
        output.accept(BRIDGE_ENERGY_HATCH);
        output.accept(ENERGY_INPUT_HATCH);
        output.accept(FLUID_HATCH);
        output.accept(FLUID_PIPE_LV);
        output.accept(FLUID_PIPE_TITANIUM);
        output.accept(FLUID_TANK);
        output.accept(CREATIVE_FLUID_TANK);
        output.accept(OBSERVATORY);
        output.accept(ASTRONOMICAL_CASING);
        output.accept(ASTRONOMICAL_GLASS);
        output.accept(CELESTIAL_MECHANISM);
        output.accept(CELESTIAL_CONTROL_TOWER);
        output.accept(DATA_HATCH);
        output.accept(PLANETARY_REGOLITH);
        output.accept(MARS_ROCK);
        output.accept(MARS_DIRT);
        output.accept(MARS_GRASS);
        output.accept(MARS_RED_SAND);
        output.accept(MOON_ROCK);
        output.accept(ANCIENT_MOON_ROCK);
        output.accept(MOON_SAND);
        oreBlocks().forEach(block -> output.accept(block.get()));
        output.accept(SPACE_SUIT_HELMET);
        output.accept(SPACE_SUIT_CHEST_PLATE);
        output.accept(SPACE_SUIT_LEGGINGS);
        output.accept(SPACE_SUIT_BOOTS);
        output.accept(LUNAR_SPACE_SUIT_HELMET);
        output.accept(LUNAR_SPACE_SUIT_CHEST_PLATE);
        output.accept(LUNAR_SPACE_SUIT_LEGGINGS);
        output.accept(LUNAR_SPACE_SUIT_BOOTS);
        output.accept(ROCKET_FUEL.bucket());
        materialItems().forEach(item -> output.accept(item.get()));
    }

    public static void register(IEventBus bus) {
        dev.kmutliblock.registry.ApiContent.registerDedicatedController(RoomDefinitions.SPACE_BASE_ID,
                () -> SPACE_BASE_CONTROLLER.get().asItem().getDefaultInstance());
        aliasBlockAndItem("space_item_bus", dev.kmutliblock.registry.ApiContent.ITEM_INPUT_BUSES.get(dev.kmutliblock.voltage.NFVoltageTier.HV));
        aliasBlockAndItem("celestial_data_hatch", DATA_HATCH);
        aliasBlockAndItem("observation_casing", ASTRONOMICAL_CASING);
        aliasBlockAndItem("astronomical_lens", ASTRONOMICAL_GLASS);
        // Rockets store numeric fuel units. Loaders, tanks and inventory stacks use registry IDs.
        for (String namespace : List.of(SpacedCore.MOD_ID, "spaced_core")) {
            ResourceLocation oldFuel = ResourceLocation.fromNamespaceAndPath(namespace, "rocket_fuel");
            FLUID_TYPES.addAlias(oldFuel, ROCKET_FUEL.fluidType().getId());
            FLUIDS.addAlias(oldFuel, ROCKET_FUEL.fluid().getId());
            ITEMS.addAlias(oldFuel.withSuffix("_bucket"), ROCKET_FUEL.bucket().getId());
        }
        BLOCKS.register(bus); ITEMS.register(bus); FLUID_TYPES.register(bus); FLUIDS.register(bus); ENTITY_TYPES.register(bus); BLOCK_ENTITY_TYPES.register(bus); MENU_TYPES.register(bus); DATA_COMPONENTS.register(bus); ARMOR_MATERIALS.register(bus); MOB_EFFECTS.register(bus);
        bus.addListener(NFContent::registerCapabilities);
    }

    private static void aliasBlockAndItem(String previous, DeferredBlock<?> replacement) {
        BLOCKS.addAlias(id(previous), replacement.getId());
        ITEMS.addAlias(id(previous), replacement.getId());
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent e) {
        e.registerItem(Capabilities.FluidHandler.ITEM,
                (stack, context) -> ((SpaceSuitItem) stack.getItem()).fluidHandler(stack),
                SPACE_SUIT_CHEST_PLATE.get());
        e.registerItem(Capabilities.FluidHandler.ITEM,
                (stack, context) -> ((SpaceSuitItem) stack.getItem()).fluidHandler(stack),
                LUNAR_SPACE_SUIT_CHEST_PLATE.get());
        dev.oriontech.neoforge.api.rdu.RduCapabilities.register(e);
        e.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ITEM_BUS_BLOCK_ENTITY.get(), (be, side) -> be.getItemHandler(side));
        e.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ROCKET_ITEM_LOADER_BLOCK_ENTITY.get(), RocketItemLoaderBlockEntity::itemHandler);
        e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, FLUID_HATCH_BLOCK_ENTITY.get(), (be, side) -> be.getFluidHandler(side));
        e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, FLUID_TANK_BLOCK_ENTITY.get(), (be, side) -> be.getFluidHandler(side));
        e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CREATIVE_FLUID_TANK_BLOCK_ENTITY.get(), (be, side) -> be.getFluidHandler(side));
        // Rocket fuel/fluid loaders expose their internal loader tank to the same
        // NeoForge capability used by steel fluid pipes.  The assembler returns
        // null from fluidHandler(), so it remains a non-fluid endpoint.
        e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ROCKET_FACILITY_BLOCK_ENTITY.get(), (be, side) -> be.fluidHandler(side));
        e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, ENERGY_INPUT_HATCH_BLOCK_ENTITY.get(), (be, side) -> be);
        e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, COPPER_WIRE_BLOCK_ENTITY.get(), (be, side) -> be);
        e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, TITANIUM_WIRE_BLOCK_ENTITY.get(), (be, side) -> be);
        e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, CREATIVE_POWER_BLOCK_ENTITY.get(), (be, side) -> be);
    }

    private static GasRegistration registerGas(String name, int color, int temperature) {
        return registerGas(name, color, temperature, true);
    }

    private static GasRegistration registerGas(String name, int color, int temperature, boolean exposeBucket) {
        DeferredHolder<FluidType, FluidType> type = FLUID_TYPES.register(name, () -> new NFGasFluidType(FluidType.Properties.create().density(1_000).viscosity(1_000).temperature(temperature).sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL).sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY), color));
        ResourceLocation bucketId = id(name + "_bucket");
        DeferredHolder<Fluid, NFGasFluid> fluid = FLUIDS.register(name, () -> new NFGasFluid(type, () -> BuiltInRegistries.ITEM.get(bucketId)));
        DeferredItem<GasBucketItem> bucket = exposeBucket
                ? ITEMS.register(name + "_bucket", () -> new GasBucketItem(fluid.get(), new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET)))
                : null;
        GasRegistration registration = new GasRegistration(name, color, type, fluid, bucket); GASES.put(name, registration); return registration;
    }
    public static Collection<GasRegistration> gases() { return GASES.values(); }
    public static int clientFluidId(Fluid fluid) {
        return BuiltInRegistries.FLUID.getId(fluid);
    }
    public static Fluid clientFluidById(int id) {
        var fluid = BuiltInRegistries.FLUID.byId(id & 0xFFFF);
        return fluid == null ? Fluids.EMPTY : fluid;
    }
    public static DeferredBlock<EnergyInputHatchBlock> energyInputHatch(dev.spacedcore.voltage.NFVoltageTier tier) { return ENERGY_INPUT_HATCH; }
    public static DeferredBlock<FluidHatchBlock> fluidInputHatch(dev.spacedcore.voltage.NFVoltageTier tier) { return FLUID_HATCH; }
    public static DeferredBlock<FluidHatchBlock> fluidOutputHatch(dev.spacedcore.voltage.NFVoltageTier tier) { return FLUID_HATCH; }
    public static Collection<DeferredBlock<Block>> materialBlocks() { return List.of(); }
    public static Collection<DeferredBlock<TintedOreBlock>> oreBlocks() { return List.copyOf(ORE_BLOCKS.values()); }
    public static Collection<DeferredItem<TintedMaterialItem>> materialItems() {
        return BASIC_METAL_FORMS.values().stream().flatMap(forms -> forms.values().stream()).toList();
    }
    public static Collection<DeferredItem<Item>> magneticRods() { return List.of(); }
    public static DeferredItem<? extends Item> materialIngot(NFMaterial material) {
        if (material == NFMaterial.NBB_ALLOY) return NBB_ALLOY_INGOT;
        if (material == NFMaterial.NIOBIUM) return dev.oriontech.neoforge.registry.ModItems.NIOBIUM_INGOT;
        DeferredItem<TintedMaterialItem> item = BASIC_METAL_FORMS
                .getOrDefault(material, Map.of())
                .get(MaterialForm.INGOT);
        if (item == null) throw new IllegalArgumentException("Unregistered ingot " + material.id());
        return item;
    }
    public static DeferredItem<? extends Item> materialRawOre(NFMaterial material) {
        DeferredItem<TintedMaterialItem> rawOre = BASIC_METAL_FORMS
                .getOrDefault(material, Map.of())
                .get(MaterialForm.RAW_ORE);
        return rawOre != null ? rawOre : materialIngot(material);
    }
    public static Optional<DeferredBlock<Block>> oreBlock(NFMaterial material, OreHost host) {
        return Optional.empty();
    }

    private static DeferredBlock<TintedOreBlock> registerOreBlock(String blockId, NFMaterial material) {
        DeferredBlock<TintedOreBlock> block = BLOCKS.registerBlock(
                blockId,
                properties -> new TintedOreBlock(terrain(properties), material),
                BlockBehaviour.Properties.of().requiresCorrectToolForDrops().strength(3.0F, 3.0F)
        );
        ITEMS.registerSimpleBlockItem(blockId, block);
        ORE_BLOCKS.put(blockId, block);
        return block;
    }

    public record GasRegistration(String id, int color, DeferredHolder<FluidType, FluidType> fluidType, DeferredHolder<Fluid, NFGasFluid> fluid, DeferredItem<GasBucketItem> bucket) { }

    private static void registerBasicMetal(NFMaterial material, MaterialForm... itemForms) {
        Map<MaterialForm, DeferredItem<TintedMaterialItem>> forms = new EnumMap<>(MaterialForm.class);
        for (MaterialForm form : itemForms) {
            forms.put(form, ITEMS.register(
                    material.id() + "_" + form.id(),
                    () -> new TintedMaterialItem(new Item.Properties(), material, form)
            ));
        }
        BASIC_METAL_FORMS.put(material, Map.copyOf(forms));
    }

    private NFContent() { }
}
