package dev.oriontech.neoforge.registry;

import dev.oriontech.common.OrionTech;
import dev.oriontech.neoforge.battery.EnergyBatteryItem;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.substation.block.SubstationBatteryBlock;
import dev.oriontech.neoforge.laser.LaserCoreItem;
import dev.spacedcore.item.GasBucketItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

/** Orion's Tech 금속과 부품 아이템 등록부. */
public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(OrionTech.MOD_ID);
    public static final DeferredItem<EnergyBatteryItem> ENERGY_BATTERY = ITEMS.register("energy_battery",
            () -> new EnergyBatteryItem(() -> SubstationBatteryBlock.capacity(PowerTier.HV)));
    public static final DeferredItem<EnergyBatteryItem> LARGE_ENERGY_BATTERY = ITEMS.register("large_energy_battery",
            () -> new EnergyBatteryItem(() -> SubstationBatteryBlock.capacity(PowerTier.EV)));
    public static final DeferredItem<EnergyBatteryItem> ENERGY_ORB = ITEMS.register("energy_orb",
            () -> new EnergyBatteryItem(() -> 50_000_000L));
    public static final DeferredItem<Item> NOCOZOS_DELICIOUS_S3_ORANGE = ITEMS.register(
            "nocozos_delicious_s3_orange", () -> new Item(new Item.Properties()
                    .food(new FoodProperties.Builder().nutrition(20).saturationModifier(0.5F).alwaysEdible()
                            .effect(() -> new MobEffectInstance(MobEffects.SATURATION, 5 * 60 * 20, 4), 1F).build())
                    .component(DataComponents.LORE, new ItemLore(List.of(
                            orangeTooltip("origin"), orangeTooltip("seeds"),
                            orangeTooltip("markets"), orangeTooltip("strawberry"))))));
    public static final DeferredItem<Item> CLIPBOARD = ITEMS.register("clipboard", dev.oriontech.neoforge.clipboard.ClipboardItem::new);
    public static final DeferredItem<Item> REDSTONE_CONTROLLER_MODULE = ITEMS.registerSimpleItem("redstone_controller_module");
    public static final DeferredItem<Item> REDSTONE_CONTROL_HATCH = ITEMS.register("redstone_control_hatch", () -> new BlockItem(ModBlocks.REDSTONE_CONTROL_HATCH.get(),new Item.Properties()));
    public static final DeferredItem<Item> REDSTONE_CABLE = ITEMS.register("redstone_cable", () -> new BlockItem(ModBlocks.REDSTONE_CABLE.get(),new Item.Properties()));
    public static final DeferredItem<Item> FIXED_REDSTONE_CABLE = ITEMS.register("constant_redstone_cable", () -> new BlockItem(ModBlocks.FIXED_REDSTONE_CABLE.get(),new Item.Properties()));
    public static final DeferredItem<Item> REPEATER_REDSTONE_CABLE = ITEMS.register("repeater_redstone_cable", () -> new BlockItem(ModBlocks.REPEATER_REDSTONE_CABLE.get(),new Item.Properties()));
    static {
        // Only placed cables migrate to repeaters. Loose items remain fixed-strength cables.
        ITEMS.addAlias(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(OrionTech.MOD_ID,"fixed_redstone_cable"),
                FIXED_REDSTONE_CABLE.getId());
    }
    public static final DeferredItem<Item> NOT_GATE = ITEMS.register("not_gate", () -> new BlockItem(ModBlocks.NOT_GATE.get(),new Item.Properties()));
    public static final DeferredItem<Item> AND_GATE = ITEMS.register("and_gate", () -> new BlockItem(ModBlocks.AND_GATE.get(),new Item.Properties()));
    public static final DeferredItem<Item> OR_GATE = ITEMS.register("or_gate", () -> new BlockItem(ModBlocks.OR_GATE.get(),new Item.Properties()));
    public static final DeferredItem<Item> XOR_GATE = ITEMS.register("xor_gate", () -> new BlockItem(ModBlocks.XOR_GATE.get(),new Item.Properties()));
    public static final DeferredItem<Item> RS_LATCH = ITEMS.register("rs_latch", () -> new BlockItem(ModBlocks.RS_LATCH.get(),new Item.Properties()));
    public static final DeferredItem<Item> MEMORY_TOGGLE = ITEMS.register("memory_toggle", () -> new BlockItem(ModBlocks.MEMORY_TOGGLE.get(),new Item.Properties()));
    public static final DeferredItem<Item> TIMER = ITEMS.register("timer", () -> new BlockItem(ModBlocks.TIMER.get(),new Item.Properties()));
    public static final DeferredItem<Item> ME_INTEGRATION_MODULE = ITEMS.registerSimpleItem("me_integration_module");
    public static final DeferredItem<Item> RAINBOW_BLOCK = ITEMS.register("rainbow_block", () -> new BlockItem(ModBlocks.RAINBOW_BLOCK.get(), new Item.Properties()));
    public static final DeferredItem<Item> BLACK_HOLE = ITEMS.register("black_hole", () -> new BlockItem(ModBlocks.BLACK_HOLE.get(), new Item.Properties()));
    public static final DeferredItem<Item> HEAT_MONITOR = ITEMS.register("heat_monitor", dev.oriontech.neoforge.heat.HeatMonitor::new);
    public static final DeferredItem<Item> VEIN_FINDER=ITEMS.register("vein_finder",()->new dev.oriontech.neoforge.drill.VeinFinderItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> HOSTILE_ENTITY_DEPROGRAMMER=ITEMS.register("hostile_entity_deprogrammer",()->new dev.oriontech.neoforge.deprogrammer.HostileEntityDeprogrammerItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> PERSONAL_SUSPENSOR=ITEMS.register("personal_suspensor",()->new dev.oriontech.neoforge.suspensor.PersonalSuspensorItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> PERSONAL_MATTER_DISASSEMBLER=ITEMS.register("personal_matter_disassembler",()->new dev.oriontech.neoforge.disassembler.PersonalMatterDisassemblerItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> TRASH_CAN=ITEMS.register("trash_can",()->new BlockItem(dev.oriontech.neoforge.trash.TrashCan.BLOCK.get(),new Item.Properties()));

    public static final DeferredItem<Item> STAINLESS_STEEL_INGOT = ITEMS.registerSimpleItem("stainless_steel_ingot");
    public static final DeferredItem<Item> STAINLESS_STEEL_PLATE = ITEMS.registerSimpleItem("stainless_steel_plate");
    public static final DeferredItem<Item> STAINLESS_STEEL_FOIL = ITEMS.registerSimpleItem("stainless_steel_foil");
    public static final DeferredItem<Item> STAINLESS_STEEL_DUST = ITEMS.registerSimpleItem("stainless_steel_dust");
    public static final DeferredItem<Item> STAINLESS_STEEL_RING = ITEMS.registerSimpleItem("stainless_steel_ring");
    public static final DeferredItem<Item> STAINLESS_STEEL_ROTOR = ITEMS.registerSimpleItem("stainless_steel_rotor");
    public static final DeferredItem<Item> STAINLESS_STEEL_ROD = ITEMS.registerSimpleItem("stainless_steel_rod");
    public static final DeferredItem<Item> ELECTRUM_INGOT = ITEMS.registerSimpleItem("electrum_ingot");
    public static final DeferredItem<Item> ELECTRUM_PLATE = ITEMS.registerSimpleItem("electrum_plate");
    public static final DeferredItem<Item> ELECTRUM_FOIL = ITEMS.registerSimpleItem("electrum_foil");
    public static final DeferredItem<Item> ELECTRUM_DUST = ITEMS.registerSimpleItem("electrum_dust");
    public static final DeferredItem<Item> ELECTRUM_RING = ITEMS.registerSimpleItem("electrum_ring");
    public static final DeferredItem<Item> ELECTRUM_ROTOR = ITEMS.registerSimpleItem("electrum_rotor");
    public static final DeferredItem<Item> ELECTRUM_ROD = ITEMS.registerSimpleItem("electrum_rod");
    public static final DeferredItem<Item> COMPUTRONIUM_INGOT = ITEMS.registerSimpleItem("computronium_ingot");
    public static final DeferredItem<Item> COMPUTRONIUM_PLATE = ITEMS.registerSimpleItem("computronium_plate");
    public static final DeferredItem<Item> COMPUTRONIUM_FOIL = ITEMS.registerSimpleItem("computronium_foil");
    public static final DeferredItem<Item> COMPUTRONIUM_DUST = ITEMS.registerSimpleItem("computronium_dust");
    public static final DeferredItem<Item> COMPUTRONIUM_RING = ITEMS.registerSimpleItem("computronium_ring");
    public static final DeferredItem<Item> COMPUTRONIUM_ROTOR = ITEMS.registerSimpleItem("computronium_rotor");
    public static final DeferredItem<Item> COMPUTRONIUM_ROD = ITEMS.registerSimpleItem("computronium_rod");
    public static final DeferredItem<Item> LEAD_INGOT = ITEMS.registerSimpleItem("lead_ingot");
    public static final DeferredItem<Item> LEAD_PLATE = ITEMS.registerSimpleItem("lead_plate");
    public static final DeferredItem<Item> LEAD_FOIL = ITEMS.registerSimpleItem("lead_foil");
    public static final DeferredItem<Item> LEAD_DUST = ITEMS.registerSimpleItem("lead_dust");
    public static final DeferredItem<Item> LEAD_RING = ITEMS.registerSimpleItem("lead_ring");
    public static final DeferredItem<Item> LEAD_ROTOR = ITEMS.registerSimpleItem("lead_rotor");
    public static final DeferredItem<Item> LEAD_ROD = ITEMS.registerSimpleItem("lead_rod");
    public static final DeferredItem<Item> SOLDER_ALLOY_INGOT = ITEMS.registerSimpleItem("solder_alloy_ingot");
    public static final DeferredItem<Item> SOLDER_ALLOY_DUST = ITEMS.registerSimpleItem("solder_alloy_dust");
    public static final DeferredItem<Item> LARGE_FURNACE_CONTROLLER = ITEMS.register("large_furnace_controller", () -> new BlockItem(ModBlocks.LARGE_FURNACE_CONTROLLER.get(), new Item.Properties()));
    public static final DeferredItem<Item> ELECTRIC_BLAST_FURNACE_CONTROLLER = ITEMS.register("electric_blast_furnace_controller", () -> new BlockItem(ModBlocks.ELECTRIC_BLAST_FURNACE_CONTROLLER.get(), new Item.Properties()));
    public static final DeferredItem<Item> TMC_CONTROLLER = ITEMS.register("thermobaric_metallurgical_complex_controller", () -> new BlockItem(ModBlocks.TMC_CONTROLLER.get(), new Item.Properties()));
    public static final DeferredItem<Item> ALUMINUM_INGOT = ITEMS.registerSimpleItem("aluminum_ingot" );
    public static final DeferredItem<Item> ALUMINUM_PLATE = ITEMS.registerSimpleItem("aluminum_plate" );
    public static final DeferredItem<Item> ALUMINUM_FOIL = ITEMS.registerSimpleItem("aluminum_foil" );
    public static final DeferredItem<Item> ALUMINUM_DUST = ITEMS.registerSimpleItem("aluminum_dust" );
    public static final DeferredItem<Item> ALUMINUM_RING = ITEMS.registerSimpleItem("aluminum_ring" );
    public static final DeferredItem<Item> ALUMINUM_ROTOR = ITEMS.registerSimpleItem("aluminum_rotor" );
    public static final DeferredItem<Item> TITANIUM_INGOT = ITEMS.registerSimpleItem("titanium_ingot");
    public static final DeferredItem<Item> TITANIUM_PLATE = ITEMS.registerSimpleItem("titanium_plate");
    public static final DeferredItem<Item> TITANIUM_FOIL = ITEMS.registerSimpleItem("titanium_foil");
    public static final DeferredItem<Item> TITANIUM_DUST = ITEMS.registerSimpleItem("titanium_dust");
    public static final DeferredItem<Item> TITANIUM_RING = ITEMS.registerSimpleItem("titanium_ring");
    public static final DeferredItem<Item> TITANIUM_ROTOR = ITEMS.registerSimpleItem("titanium_rotor");
    public static final DeferredItem<Item> TITANIUM_ROD = ITEMS.registerSimpleItem("titanium_rod");
    public static final DeferredItem<Item> TUNGSTEN_STEEL_INGOT = ITEMS.registerSimpleItem("tungsten_steel_ingot");
    public static final DeferredItem<Item> TUNGSTEN_STEEL_PLATE = ITEMS.registerSimpleItem("tungsten_steel_plate");
    public static final DeferredItem<Item> TUNGSTEN_STEEL_FOIL = ITEMS.registerSimpleItem("tungsten_steel_foil");
    public static final DeferredItem<Item> TUNGSTEN_STEEL_DUST = ITEMS.registerSimpleItem("tungsten_steel_dust");
    public static final DeferredItem<Item> TUNGSTEN_STEEL_RING = ITEMS.registerSimpleItem("tungsten_steel_ring");
    public static final DeferredItem<Item> TUNGSTEN_STEEL_ROTOR = ITEMS.registerSimpleItem("tungsten_steel_rotor");
    public static final DeferredItem<Item> TUNGSTEN_STEEL_ROD = ITEMS.registerSimpleItem("tungsten_steel_rod");
    public static final DeferredItem<Item> TUNGSTEN_INGOT = ITEMS.registerSimpleItem("tungsten_ingot");
    public static final DeferredItem<Item> TUNGSTEN_PLATE = ITEMS.registerSimpleItem("tungsten_plate");
    public static final DeferredItem<Item> TUNGSTEN_FOIL = ITEMS.registerSimpleItem("tungsten_foil");
    public static final DeferredItem<Item> TUNGSTEN_DUST = ITEMS.registerSimpleItem("tungsten_dust");
    public static final DeferredItem<Item> TUNGSTEN_RING = ITEMS.registerSimpleItem("tungsten_ring");
    public static final DeferredItem<Item> TUNGSTEN_ROTOR = ITEMS.registerSimpleItem("tungsten_rotor");
    public static final DeferredItem<Item> TUNGSTEN_ROD = ITEMS.registerSimpleItem("tungsten_rod");
    public static final DeferredItem<Item> MOLYBDENUM_INGOT = ITEMS.registerSimpleItem("molybdenum_ingot");
    public static final DeferredItem<Item> LITHIUM_INGOT = ITEMS.registerSimpleItem("lithium_ingot");
    public static final DeferredItem<Item> MOLYBDENUM_PLATE = ITEMS.registerSimpleItem("molybdenum_plate");
    public static final DeferredItem<Item> LITHIUM_PLATE = ITEMS.registerSimpleItem("lithium_plate");
    public static final DeferredItem<Item> MOLYBDENUM_FOIL = ITEMS.registerSimpleItem("molybdenum_foil");
    public static final DeferredItem<Item> LITHIUM_FOIL = ITEMS.registerSimpleItem("lithium_foil");
    public static final DeferredItem<Item> ILMENITE_DUST = ITEMS.registerSimpleItem("ilmenite_dust");
    public static final DeferredItem<Item> PHOSPHORUS_DUST = ITEMS.registerSimpleItem("phosphorus_dust");
    public static final DeferredItem<Item> ANTIMONY_INGOT = ITEMS.registerSimpleItem("antimony_ingot");
    public static final DeferredItem<Item> ANTIMONY_DUST = ITEMS.registerSimpleItem("antimony_dust");
    public static final DeferredItem<Item> OSMIRIDIUM_INGOT = ITEMS.registerSimpleItem("osmiridium_ingot");
    public static final DeferredItem<Item> OSMIRIDIUM_PLATE = ITEMS.registerSimpleItem("osmiridium_plate");
    public static final DeferredItem<Item> OSMIRIDIUM_FOIL = ITEMS.registerSimpleItem("osmiridium_foil");
    public static final DeferredItem<Item> OSMIRIDIUM_RING = ITEMS.registerSimpleItem("osmiridium_ring");
    public static final DeferredItem<Item> OSMIRIDIUM_ROTOR = ITEMS.registerSimpleItem("osmiridium_rotor");
    public static final DeferredItem<Item> OSMIRIDIUM_DUST = ITEMS.registerSimpleItem("osmiridium_dust");
    public static final DeferredItem<Item> OSMIRIDIUM_ROD = ITEMS.registerSimpleItem("osmiridium_rod");
    public static final DeferredItem<Item> SAMARIUM_INGOT = ITEMS.registerSimpleItem("samarium_ingot");
    public static final DeferredItem<Item> SAMARIUM_DUST = ITEMS.registerSimpleItem("samarium_dust");
    public static final DeferredItem<Item> SAMARIUM_ROD = ITEMS.registerSimpleItem("samarium_rod");
    public static final DeferredItem<Item> SAMARIUM_MAGNETIC_ROD = ITEMS.registerSimpleItem("samarium_magnetic_rod");
    // 나이오븀 주괴와 막대는 통합 Spaced Core의 NFContent에서 등록한다.
    public static final DeferredItem<Item> NIOBIUM_INGOT = ITEMS.registerSimpleItem("niobium_ingot");
    public static final DeferredItem<Item> NIOBIUM_DUST = ITEMS.registerSimpleItem("niobium_dust");
    public static final DeferredItem<Item> NIOBIUM_PLATE = ITEMS.registerSimpleItem("niobium_plate");
    public static final DeferredItem<Item> NIOBIUM_FOIL = ITEMS.registerSimpleItem("niobium_foil");
    public static final DeferredItem<Item> NIOBIUM_ROD = ITEMS.registerSimpleItem("niobium_rod");
    public static final DeferredItem<Item> NIOBIUM_RING = ITEMS.registerSimpleItem("niobium_ring");
    public static final DeferredItem<Item> NIOBIUM_ROTOR = ITEMS.registerSimpleItem("niobium_rotor");
    public static final DeferredItem<Item> NIOBIUM_TITANIUM_INGOT = ITEMS.registerSimpleItem("niobium_titanium_ingot");
    public static final DeferredItem<Item> NIOBIUM_TITANIUM_DUST = ITEMS.registerSimpleItem("niobium_titanium_dust");
    public static final DeferredItem<Item> NIOBIUM_TITANIUM_PLATE = ITEMS.registerSimpleItem("niobium_titanium_plate");
    public static final DeferredItem<Item> NIOBIUM_TITANIUM_FOIL = ITEMS.registerSimpleItem("niobium_titanium_foil");
    public static final DeferredItem<Item> RHODIUM_INGOT = ITEMS.registerSimpleItem("rhodium_ingot");
    public static final DeferredItem<Item> RHODIUM_DUST = ITEMS.registerSimpleItem("rhodium_dust");
    public static final DeferredItem<Item> RHODIUM_PLATE = ITEMS.registerSimpleItem("rhodium_plate");
    public static final DeferredItem<Item> RHODIUM_FOIL = ITEMS.registerSimpleItem("rhodium_foil");
    public static final DeferredItem<Item> RHODIUM_RING = ITEMS.registerSimpleItem("rhodium_ring");
    public static final DeferredItem<Item> RHODIUM_ROTOR = ITEMS.registerSimpleItem("rhodium_rotor");
    public static final DeferredItem<Item> RHODIUM_ROD = ITEMS.registerSimpleItem("rhodium_rod");
    public static final DeferredItem<Item> PLATINUM_INGOT = ITEMS.registerSimpleItem("platinum_ingot");
    public static final DeferredItem<Item> PLATINUM_DUST = ITEMS.registerSimpleItem("platinum_dust");
    public static final DeferredItem<Item> PLATINUM_PLATE = ITEMS.registerSimpleItem("platinum_plate");
    public static final DeferredItem<Item> PLATINUM_FOIL = ITEMS.registerSimpleItem("platinum_foil");
    public static final DeferredItem<Item> PLATINUM_RING = ITEMS.registerSimpleItem("platinum_ring");
    public static final DeferredItem<Item> PLATINUM_ROTOR = ITEMS.registerSimpleItem("platinum_rotor");
    public static final DeferredItem<Item> PLATINUM_ROD = ITEMS.registerSimpleItem("platinum_rod");
    public static final DeferredItem<Item> RHODIUM_PLATINUM_INGOT = ITEMS.registerSimpleItem("rhodium_platinum_ingot");
    public static final DeferredItem<Item> RHODIUM_PLATINUM_DUST = ITEMS.registerSimpleItem("rhodium_platinum_dust");
    public static final DeferredItem<Item> RHODIUM_PLATINUM_PLATE = ITEMS.registerSimpleItem("rhodium_platinum_plate");
    public static final DeferredItem<Item> RHODIUM_PLATINUM_FOIL = ITEMS.registerSimpleItem("rhodium_platinum_foil");
    public static final DeferredItem<Item> RHODIUM_PLATINUM_RING = ITEMS.registerSimpleItem("rhodium_platinum_ring");
    public static final DeferredItem<Item> RHODIUM_PLATINUM_ROTOR = ITEMS.registerSimpleItem("rhodium_platinum_rotor");
    public static final DeferredItem<Item> RHODIUM_PLATINUM_ROD = ITEMS.registerSimpleItem("rhodium_platinum_rod");
    public static final DeferredItem<Item> LEAD_TIN_BISMUTH_ALLOY_INGOT = ITEMS.registerSimpleItem("lead_tin_bismuth_alloy_ingot");
    public static final DeferredItem<Item> LEAD_TIN_BISMUTH_ALLOY_DUST = ITEMS.registerSimpleItem("lead_tin_bismuth_alloy_dust");
    public static final DeferredItem<Item> MOLYBDENUM_CARBIDE_INGOT = ITEMS.registerSimpleItem("molybdenum_carbide_ingot");
    public static final DeferredItem<Item> MOLYBDENUM_CARBIDE_DUST = ITEMS.registerSimpleItem("molybdenum_carbide_dust");
    public static final DeferredItem<Item> VANADIUM_SILICIDE_INGOT = ITEMS.registerSimpleItem("vanadium_silicide_ingot");
    public static final DeferredItem<Item> VANADIUM_SILICIDE_DUST = ITEMS.registerSimpleItem("vanadium_silicide_dust");
    public static final DeferredItem<Item> MAGNESIUM_DIBORIDE_INGOT = ITEMS.registerSimpleItem("magnesium_diboride_ingot");
    public static final DeferredItem<Item> MAGNESIUM_DIBORIDE_DUST = ITEMS.registerSimpleItem("magnesium_diboride_dust");
    public static final DeferredItem<Item> BISMUTH_INGOT = ITEMS.registerSimpleItem("bismuth_ingot");
    public static final DeferredItem<Item> PALLADIUM_INGOT = ITEMS.registerSimpleItem("palladium_ingot");
    public static final DeferredItem<Item> BISMUTH_DUST = ITEMS.registerSimpleItem("bismuth_dust");
    public static final DeferredItem<Item> PALLADIUM_DUST = ITEMS.registerSimpleItem("palladium_dust");
    public static final DeferredItem<Item> PALLADIUM_PLATE = ITEMS.registerSimpleItem("palladium_plate");
    public static final DeferredItem<Item> PALLADIUM_FOIL = ITEMS.registerSimpleItem("palladium_foil");
    public static final DeferredItem<Item> PALLADIUM_RING = ITEMS.registerSimpleItem("palladium_ring");
    public static final DeferredItem<Item> PALLADIUM_ROTOR = ITEMS.registerSimpleItem("palladium_rotor");
    public static final DeferredItem<Item> PALLADIUM_ROD = ITEMS.registerSimpleItem("palladium_rod");
    public static final DeferredItem<Item> GALLIUM_INGOT = ITEMS.registerSimpleItem("gallium_ingot");
    public static final DeferredItem<Item> GALLIUM_DUST = ITEMS.registerSimpleItem("gallium_dust");
    public static final DeferredItem<Item> GALLIUM_PLATE = ITEMS.registerSimpleItem("gallium_plate");
    public static final DeferredItem<Item> GALLIUM_FOIL = ITEMS.registerSimpleItem("gallium_foil");
    public static final DeferredItem<Item> GALLIUM_RING = ITEMS.registerSimpleItem("gallium_ring");
    public static final DeferredItem<Item> GALLIUM_ROTOR = ITEMS.registerSimpleItem("gallium_rotor");
    public static final DeferredItem<Item> GALLIUM_ROD = ITEMS.registerSimpleItem("gallium_rod");
    public static final DeferredItem<Item> VANADIUM_INGOT = ITEMS.registerSimpleItem("vanadium_ingot");
    public static final DeferredItem<Item> VANADIUM_DUST = ITEMS.registerSimpleItem("vanadium_dust");
    public static final DeferredItem<Item> BORON_DUST = ITEMS.registerSimpleItem("boron_dust");

    public static final DeferredItem<Item> MOLYBDENUM_DUST = ITEMS.registerSimpleItem("molybdenum_dust");
    public static final DeferredItem<Item> LITHIUM_DUST = ITEMS.registerSimpleItem("lithium_dust");
    public static final DeferredItem<Item> MOLYBDENUM_RING = ITEMS.registerSimpleItem("molybdenum_ring");
    public static final DeferredItem<Item> LITHIUM_RING = ITEMS.registerSimpleItem("lithium_ring");
    public static final DeferredItem<Item> MOLYBDENUM_ROTOR = ITEMS.registerSimpleItem("molybdenum_rotor");
    public static final DeferredItem<Item> LITHIUM_ROTOR = ITEMS.registerSimpleItem("lithium_rotor");
    public static final DeferredItem<Item> MOLYBDENUM_ROD = ITEMS.registerSimpleItem("molybdenum_rod");
    public static final DeferredItem<Item> LITHIUM_ROD = ITEMS.registerSimpleItem("lithium_rod");
    public static final DeferredItem<Item> NICHROME_INGOT = ITEMS.registerSimpleItem("nichrome_ingot");
    public static final DeferredItem<Item> NICHROME_PLATE = ITEMS.registerSimpleItem("nichrome_plate");
    public static final DeferredItem<Item> NICHROME_FOIL = ITEMS.registerSimpleItem("nichrome_foil");
    public static final DeferredItem<Item> NICHROME_DUST = ITEMS.registerSimpleItem("nichrome_dust");
    public static final DeferredItem<Item> NICHROME_RING = ITEMS.registerSimpleItem("nichrome_ring");
    public static final DeferredItem<Item> NICHROME_ROTOR = ITEMS.registerSimpleItem("nichrome_rotor");
    public static final DeferredItem<Item> NICHROME_ROD = ITEMS.registerSimpleItem("nichrome_rod");
    public static final DeferredItem<Item> INCONEL_718_INGOT = ITEMS.registerSimpleItem("inconel_718_ingot");
    public static final DeferredItem<Item> INCONEL_718_PLATE = ITEMS.registerSimpleItem("inconel_718_plate");
    public static final DeferredItem<Item> INCONEL_718_FOIL = ITEMS.registerSimpleItem("inconel_718_foil");
    public static final DeferredItem<Item> INCONEL_718_DUST = ITEMS.registerSimpleItem("inconel_718_dust");
    public static final DeferredItem<Item> INCONEL_718_RING = ITEMS.registerSimpleItem("inconel_718_ring");
    public static final DeferredItem<Item> INCONEL_718_ROTOR = ITEMS.registerSimpleItem("inconel_718_rotor");
    public static final DeferredItem<Item> INCONEL_718_ROD = ITEMS.registerSimpleItem("inconel_718_rod");
    public static final DeferredItem<Item> HOT_TITANIUM_INGOT = ITEMS.registerSimpleItem("hot_titanium_ingot");
    public static final DeferredItem<Item> HOT_INCONEL_718_INGOT = ITEMS.registerSimpleItem("hot_inconel_718_ingot");
    public static final DeferredItem<Item> CHROMOLY_STEEL_INGOT = ITEMS.registerSimpleItem("chromoly_steel_ingot");
    public static final DeferredItem<Item> MAGNALIUM_INGOT = ITEMS.registerSimpleItem("magnalium_ingot");
    public static final DeferredItem<Item> NICKEL_ALUMINIDE_INGOT = ITEMS.registerSimpleItem("nickel_aluminide_ingot");
    public static final DeferredItem<Item> DURALUMIN_INGOT = ITEMS.registerSimpleItem("duralumin_ingot");
    public static final DeferredItem<Item> TITANIUM_PALLADIUM_INGOT = ITEMS.registerSimpleItem("titanium_palladium_ingot");
    public static final DeferredItem<Item> ALUMINUM_BRONZE_INGOT = ITEMS.registerSimpleItem("aluminum_bronze_ingot");
    public static final DeferredItem<Item> SILUMIN_INGOT = ITEMS.registerSimpleItem("silumin_ingot");
    public static final DeferredItem<Item> NAVAL_BRASS_INGOT = ITEMS.registerSimpleItem("naval_brass_ingot");
    public static final DeferredItem<Item> MANGANESE_STEEL_INGOT = ITEMS.registerSimpleItem("manganese_steel_ingot");
    public static final DeferredItem<Item> CHROMOLY_STEEL_PLATE = ITEMS.registerSimpleItem("chromoly_steel_plate");
    public static final DeferredItem<Item> MAGNALIUM_PLATE = ITEMS.registerSimpleItem("magnalium_plate");
    public static final DeferredItem<Item> NICKEL_ALUMINIDE_PLATE = ITEMS.registerSimpleItem("nickel_aluminide_plate");
    public static final DeferredItem<Item> DURALUMIN_PLATE = ITEMS.registerSimpleItem("duralumin_plate");
    public static final DeferredItem<Item> TITANIUM_PALLADIUM_PLATE = ITEMS.registerSimpleItem("titanium_palladium_plate");
    public static final DeferredItem<Item> ALUMINUM_BRONZE_PLATE = ITEMS.registerSimpleItem("aluminum_bronze_plate");
    public static final DeferredItem<Item> SILUMIN_PLATE = ITEMS.registerSimpleItem("silumin_plate");
    public static final DeferredItem<Item> NAVAL_BRASS_PLATE = ITEMS.registerSimpleItem("naval_brass_plate");
    public static final DeferredItem<Item> MANGANESE_STEEL_PLATE = ITEMS.registerSimpleItem("manganese_steel_plate");
    public static final DeferredItem<Item> CHROMOLY_STEEL_FOIL = ITEMS.registerSimpleItem("chromoly_steel_foil");
    public static final DeferredItem<Item> MAGNALIUM_FOIL = ITEMS.registerSimpleItem("magnalium_foil");
    public static final DeferredItem<Item> NICKEL_ALUMINIDE_FOIL = ITEMS.registerSimpleItem("nickel_aluminide_foil");
    public static final DeferredItem<Item> DURALUMIN_FOIL = ITEMS.registerSimpleItem("duralumin_foil");
    public static final DeferredItem<Item> TITANIUM_PALLADIUM_FOIL = ITEMS.registerSimpleItem("titanium_palladium_foil");
    public static final DeferredItem<Item> ALUMINUM_BRONZE_FOIL = ITEMS.registerSimpleItem("aluminum_bronze_foil");
    public static final DeferredItem<Item> SILUMIN_FOIL = ITEMS.registerSimpleItem("silumin_foil");
    public static final DeferredItem<Item> NAVAL_BRASS_FOIL = ITEMS.registerSimpleItem("naval_brass_foil");
    public static final DeferredItem<Item> MANGANESE_STEEL_FOIL = ITEMS.registerSimpleItem("manganese_steel_foil");
    public static final DeferredItem<Item> CHROMOLY_STEEL_DUST = ITEMS.registerSimpleItem("chromoly_steel_dust");
    public static final DeferredItem<Item> MAGNALIUM_DUST = ITEMS.registerSimpleItem("magnalium_dust");
    public static final DeferredItem<Item> NICKEL_ALUMINIDE_DUST = ITEMS.registerSimpleItem("nickel_aluminide_dust");
    public static final DeferredItem<Item> DURALUMIN_DUST = ITEMS.registerSimpleItem("duralumin_dust");
    public static final DeferredItem<Item> TITANIUM_PALLADIUM_DUST = ITEMS.registerSimpleItem("titanium_palladium_dust");
    public static final DeferredItem<Item> ALUMINUM_BRONZE_DUST = ITEMS.registerSimpleItem("aluminum_bronze_dust");
    public static final DeferredItem<Item> SILUMIN_DUST = ITEMS.registerSimpleItem("silumin_dust");
    public static final DeferredItem<Item> NAVAL_BRASS_DUST = ITEMS.registerSimpleItem("naval_brass_dust");
    public static final DeferredItem<Item> MANGANESE_STEEL_DUST = ITEMS.registerSimpleItem("manganese_steel_dust");
    public static final DeferredItem<Item> CHROMOLY_STEEL_RING = ITEMS.registerSimpleItem("chromoly_steel_ring");
    public static final DeferredItem<Item> MAGNALIUM_RING = ITEMS.registerSimpleItem("magnalium_ring");
    public static final DeferredItem<Item> NICKEL_ALUMINIDE_RING = ITEMS.registerSimpleItem("nickel_aluminide_ring");
    public static final DeferredItem<Item> DURALUMIN_RING = ITEMS.registerSimpleItem("duralumin_ring");
    public static final DeferredItem<Item> TITANIUM_PALLADIUM_RING = ITEMS.registerSimpleItem("titanium_palladium_ring");
    public static final DeferredItem<Item> ALUMINUM_BRONZE_RING = ITEMS.registerSimpleItem("aluminum_bronze_ring");
    public static final DeferredItem<Item> SILUMIN_RING = ITEMS.registerSimpleItem("silumin_ring");
    public static final DeferredItem<Item> NAVAL_BRASS_RING = ITEMS.registerSimpleItem("naval_brass_ring");
    public static final DeferredItem<Item> MANGANESE_STEEL_RING = ITEMS.registerSimpleItem("manganese_steel_ring");
    public static final DeferredItem<Item> CHROMOLY_STEEL_ROTOR = ITEMS.registerSimpleItem("chromoly_steel_rotor");
    public static final DeferredItem<Item> MAGNALIUM_ROTOR = ITEMS.registerSimpleItem("magnalium_rotor");
    public static final DeferredItem<Item> NICKEL_ALUMINIDE_ROTOR = ITEMS.registerSimpleItem("nickel_aluminide_rotor");
    public static final DeferredItem<Item> DURALUMIN_ROTOR = ITEMS.registerSimpleItem("duralumin_rotor");
    public static final DeferredItem<Item> TITANIUM_PALLADIUM_ROTOR = ITEMS.registerSimpleItem("titanium_palladium_rotor");
    public static final DeferredItem<Item> ALUMINUM_BRONZE_ROTOR = ITEMS.registerSimpleItem("aluminum_bronze_rotor");
    public static final DeferredItem<Item> SILUMIN_ROTOR = ITEMS.registerSimpleItem("silumin_rotor");
    public static final DeferredItem<Item> NAVAL_BRASS_ROTOR = ITEMS.registerSimpleItem("naval_brass_rotor");
    public static final DeferredItem<Item> MANGANESE_STEEL_ROTOR = ITEMS.registerSimpleItem("manganese_steel_rotor");
    public static final DeferredItem<Item> CHROMOLY_STEEL_ROD = ITEMS.registerSimpleItem("chromoly_steel_rod");
    public static final DeferredItem<Item> MAGNALIUM_ROD = ITEMS.registerSimpleItem("magnalium_rod");
    public static final DeferredItem<Item> NICKEL_ALUMINIDE_ROD = ITEMS.registerSimpleItem("nickel_aluminide_rod");
    public static final DeferredItem<Item> DURALUMIN_ROD = ITEMS.registerSimpleItem("duralumin_rod");
    public static final DeferredItem<Item> TITANIUM_PALLADIUM_ROD = ITEMS.registerSimpleItem("titanium_palladium_rod");
    public static final DeferredItem<Item> ALUMINUM_BRONZE_ROD = ITEMS.registerSimpleItem("aluminum_bronze_rod");
    public static final DeferredItem<Item> SILUMIN_ROD = ITEMS.registerSimpleItem("silumin_rod");
    public static final DeferredItem<Item> NAVAL_BRASS_ROD = ITEMS.registerSimpleItem("naval_brass_rod");
    public static final DeferredItem<Item> MANGANESE_STEEL_ROD = ITEMS.registerSimpleItem("manganese_steel_rod");
    public static final DeferredItem<Item> HOT_CHROMOLY_STEEL_INGOT = ITEMS.registerSimpleItem("hot_chromoly_steel_ingot");
    public static final DeferredItem<Item> HOT_MAGNALIUM_INGOT = ITEMS.registerSimpleItem("hot_magnalium_ingot");
    public static final DeferredItem<Item> HOT_NICKEL_ALUMINIDE_INGOT = ITEMS.registerSimpleItem("hot_nickel_aluminide_ingot");
    public static final DeferredItem<Item> HOT_DURALUMIN_INGOT = ITEMS.registerSimpleItem("hot_duralumin_ingot");
    public static final DeferredItem<Item> HOT_TITANIUM_PALLADIUM_INGOT = ITEMS.registerSimpleItem("hot_titanium_palladium_ingot");
    public static final DeferredItem<Item> HOT_ALUMINUM_BRONZE_INGOT = ITEMS.registerSimpleItem("hot_aluminum_bronze_ingot");
    public static final DeferredItem<Item> HOT_SILUMIN_INGOT = ITEMS.registerSimpleItem("hot_silumin_ingot");
    public static final DeferredItem<Item> HOT_NAVAL_BRASS_INGOT = ITEMS.registerSimpleItem("hot_naval_brass_ingot");
    public static final DeferredItem<Item> HOT_MANGANESE_STEEL_INGOT = ITEMS.registerSimpleItem("hot_manganese_steel_ingot");
    public static final DeferredItem<Item> CARBON_DUST = ITEMS.registerSimpleItem("carbon_dust");
    public static final DeferredItem<Item> FULLERENE_DUST = ITEMS.registerSimpleItem("fullerene_dust");
    public static final DeferredItem<Item> ZIRCONIUM_DUST = ITEMS.registerSimpleItem("zirconium_dust");
    public static final DeferredItem<Item> ZIRCONIUM_INGOT = ITEMS.registerSimpleItem("zirconium_ingot");
    public static final DeferredItem<Item> ALUMINA_DUST = ITEMS.registerSimpleItem("alumina_dust");
    public static final DeferredItem<Item> HYDRATED_ALUMINA_DUST = ITEMS.registerSimpleItem("hydrated_alumina_dust");
    public static final DeferredItem<Item> ACTIVATED_ALUMINA_DUST = ITEMS.registerSimpleItem("activated_alumina_dust");
    public static final DeferredItem<Item> ZEOLITE_DUST = ITEMS.registerSimpleItem("zeolite_dust");
    public static final DeferredItem<Item> FLUORITE_DUST = ITEMS.registerSimpleItem("fluorite_dust");
    public static final DeferredItem<Item> CALCIUM_CARBONATE_DUST = ITEMS.registerSimpleItem("calcium_carbonate_dust");
    public static final DeferredItem<Item> ENDER_PEARL_DUST = ITEMS.registerSimpleItem("ender_pearl_dust");
    public static final DeferredItem<Item> END_STONE_DUST = ITEMS.registerSimpleItem("end_stone_dust");
    public static final DeferredItem<Item> ENDER_CATALYST = ITEMS.registerSimpleItem("ender_catalyst");
    public static final DeferredItem<Item> COPPER_ZINC_ALUMINA_CATALYST = ITEMS.registerSimpleItem("copper_zinc_alumina_catalyst");
    public static final DeferredItem<Item> SALT_DUST = ITEMS.registerSimpleItem("salt_dust");
    public static final DeferredItem<Item> SODIUM_DUST = ITEMS.registerSimpleItem("sodium_dust");
    public static final DeferredItem<Item> BATTERY_ALLOY_INGOT = ITEMS.registerSimpleItem("battery_alloy_ingot");
    public static final DeferredItem<Item> BATTERY_ALLOY_PLATE = ITEMS.registerSimpleItem("battery_alloy_plate");
    public static final DeferredItem<Item> BATTERY_ALLOY_FOIL = ITEMS.registerSimpleItem("battery_alloy_foil");
    public static final DeferredItem<Item> BATTERY_ALLOY_DUST = ITEMS.registerSimpleItem("battery_alloy_dust");
    public static final DeferredItem<Item> MAGNESIUM_INGOT = ITEMS.registerSimpleItem("magnesium_ingot");
    public static final DeferredItem<Item> MAGNESIUM_PLATE = ITEMS.registerSimpleItem("magnesium_plate");
    public static final DeferredItem<Item> MAGNESIUM_FOIL = ITEMS.registerSimpleItem("magnesium_foil");
    public static final DeferredItem<Item> MAGNESIUM_DUST = ITEMS.registerSimpleItem("magnesium_dust");
    public static final DeferredItem<Item> MAGNESIUM_RING = ITEMS.registerSimpleItem("magnesium_ring");
    public static final DeferredItem<Item> MAGNESIUM_ROTOR = ITEMS.registerSimpleItem("magnesium_rotor");
    public static final DeferredItem<Item> MAGNESIUM_ROD = ITEMS.registerSimpleItem("magnesium_rod");
    public static final DeferredItem<Item> MAGNESIUM_CHLORIDE_DUST = ITEMS.registerSimpleItem("magnesium_chloride_dust");
    public static final DeferredItem<Item> KANTHAL_INGOT = ITEMS.registerSimpleItem("kanthal_ingot");
    public static final DeferredItem<Item> KANTHAL_PLATE = ITEMS.registerSimpleItem("kanthal_plate");
    public static final DeferredItem<Item> KANTHAL_FOIL = ITEMS.registerSimpleItem("kanthal_foil");
    public static final DeferredItem<Item> KANTHAL_DUST = ITEMS.registerSimpleItem("kanthal_dust");
    public static final DeferredItem<Item> KANTHAL_RING = ITEMS.registerSimpleItem("kanthal_ring");
    public static final DeferredItem<Item> KANTHAL_ROTOR = ITEMS.registerSimpleItem("kanthal_rotor");
    public static final DeferredItem<Item> KANTHAL_ROD = ITEMS.registerSimpleItem("kanthal_rod");
    public static final DeferredItem<Item> GRAPHENE_INGOT = ITEMS.registerSimpleItem("graphene_ingot");
    public static final DeferredItem<Item> GRAPHENE_PLATE = ITEMS.registerSimpleItem("graphene_plate");
    public static final DeferredItem<Item> GRAPHENE_FOIL = ITEMS.registerSimpleItem("graphene_foil");
    public static final DeferredItem<Item> GRAPHENE_DUST = ITEMS.registerSimpleItem("graphene_dust");
    public static final DeferredItem<Item> GRAPHENE_RING = ITEMS.registerSimpleItem("graphene_ring");
    public static final DeferredItem<Item> GRAPHENE_ROTOR = ITEMS.registerSimpleItem("graphene_rotor");
    public static final DeferredItem<Item> GRAPHENE_ROD = ITEMS.registerSimpleItem("graphene_rod");
    public static final DeferredItem<Item> NEODYMIUM_INGOT = ITEMS.registerSimpleItem("neodymium_ingot");
    public static final DeferredItem<Item> NEODYMIUM_DUST = ITEMS.registerSimpleItem("neodymium_dust");
    public static final DeferredItem<Item> RAW_NEODYMIUM = ITEMS.registerSimpleItem("raw_neodymium");
    public static final DeferredItem<Item> NEODYMIUM_ROD = ITEMS.registerSimpleItem("neodymium_rod");
    public static final DeferredItem<Item> NEODYMIUM_MAGNETIC_ROD = ITEMS.registerSimpleItem("neodymium_magnetic_rod");
    public static final DeferredItem<Item> SILICON_INGOT = ITEMS.registerSimpleItem("silicon_ingot");
    public static final DeferredItem<Item> SILICON_PLATE = ITEMS.registerSimpleItem("silicon_plate");
    public static final DeferredItem<Item> SILICON_BOULE = ITEMS.registerSimpleItem("silicon_boule");
    public static final DeferredItem<Item> SILICON_WAFER = ITEMS.registerSimpleItem("silicon_wafer");
    public static final DeferredItem<Item> SOC_CHIP = ITEMS.registerSimpleItem("soc_chip");
    public static final DeferredItem<Item> RAM_CHIP = ITEMS.registerSimpleItem("ram_chip");
    public static final DeferredItem<Item> PMIC_CHIP = ITEMS.registerSimpleItem("pmic_chip");
    public static final DeferredItem<Item> NAND_CHIP = ITEMS.registerSimpleItem("nand_chip");
    public static final DeferredItem<Item> CPU_CHIP = ITEMS.registerSimpleItem("cpu_chip");
    public static final DeferredItem<Item> ASIC_CHIP = ITEMS.registerSimpleItem("asic_chip");
    public static final DeferredItem<Item> POLYTETRAFLUOROETHYLENE_BAR = ITEMS.registerSimpleItem("polytetrafluoroethylene_bar");
    public static final DeferredItem<Item> POLYTETRAFLUOROETHYLENE_PLATE = ITEMS.registerSimpleItem("polytetrafluoroethylene_plate");
    public static final DeferredItem<Item> POLYTETRAFLUOROETHYLENE_FOIL = ITEMS.registerSimpleItem("polytetrafluoroethylene_foil");
    public static final DeferredItem<Item> POLYETHYLENE_BAR = ITEMS.registerSimpleItem("polyethylene_bar");
    public static final DeferredItem<Item> POLYPROPYLENE_BAR = ITEMS.registerSimpleItem("polypropylene_bar");
    public static final DeferredItem<Item> POLYPROPYLENE_FOIL = ITEMS.registerSimpleItem("polypropylene_foil");
    public static final DeferredItem<Item> POLYPROPYLENE_PLATE = ITEMS.registerSimpleItem("polypropylene_plate");
    public static final DeferredItem<Item> POLYETHYLENE_PLATE = ITEMS.registerSimpleItem("polyethylene_plate");
    public static final DeferredItem<Item> POLYETHYLENE_FOIL = ITEMS.registerSimpleItem("polyethylene_foil");
    public static final DeferredItem<Item> TINY_SILICON_DUST = ITEMS.registerSimpleItem("tiny_silicon_dust");
    public static final DeferredItem<Item> SILICON_DUST = ITEMS.registerSimpleItem("silicon_dust");
    public static final DeferredItem<Item> HEATPROOF_CASING = ITEMS.register("heatproof_casing", () -> new BlockItem(ModBlocks.HEATPROOF_CASING.get(), new Item.Properties()));
    public static final DeferredItem<Item> CUPRONICKEL_COIL = ITEMS.register("cupronickel_coil", () -> new BlockItem(ModBlocks.CUPRONICKEL_COIL.get(), new Item.Properties()));
    public static final DeferredItem<Item> KANTHAL_COIL = ITEMS.register("kanthal_coil", () -> new BlockItem(ModBlocks.KANTHAL_COIL.get(), new Item.Properties()));
    public static final DeferredItem<Item> NICHROME_COIL = ITEMS.register("nichrome_coil", () -> new BlockItem(ModBlocks.NICHROME_COIL.get(), new Item.Properties()));
    public static final DeferredItem<Item> MAGMATTER_INGOT = ITEMS.registerSimpleItem("magmatter_ingot" );
    public static final DeferredItem<Item> MAGMATTER_PLATE = ITEMS.registerSimpleItem("magmatter_plate" );
    public static final DeferredItem<Item> MAGMATTER_FOIL = ITEMS.registerSimpleItem("magmatter_foil" );
    public static final DeferredItem<Item> MAGMATTER_DUST = ITEMS.registerSimpleItem("magmatter_dust" );
    public static final DeferredItem<Item> MAGMATTER_RING = ITEMS.registerSimpleItem("magmatter_ring" );
    public static final DeferredItem<Item> MAGMATTER_ROTOR = ITEMS.registerSimpleItem("magmatter_rotor" );
    public static final DeferredItem<Item> CUPRONICKEL_INGOT = ITEMS.registerSimpleItem("cupronickel_ingot");
    public static final DeferredItem<Item> CUPRONICKEL_PLATE = ITEMS.registerSimpleItem("cupronickel_plate");
    public static final DeferredItem<Item> CUPRONICKEL_FOIL = ITEMS.registerSimpleItem("cupronickel_foil");
    public static final DeferredItem<Item> CUPRONICKEL_DUST = ITEMS.registerSimpleItem("cupronickel_dust");
    public static final DeferredItem<Item> INVAR_INGOT = ITEMS.registerSimpleItem("invar_ingot");
    public static final DeferredItem<Item> INVAR_PLATE = ITEMS.registerSimpleItem("invar_plate");
    public static final DeferredItem<Item> INVAR_DUST = ITEMS.registerSimpleItem("invar_dust");
    public static final DeferredItem<Item> NICKEL_INGOT = ITEMS.registerSimpleItem("nickel_ingot");
    public static final DeferredItem<Item> NICKEL_PLATE = ITEMS.registerSimpleItem("nickel_plate");
    public static final DeferredItem<Item> NICKEL_FOIL = ITEMS.registerSimpleItem("nickel_foil");
    public static final DeferredItem<Item> NICKEL_DUST = ITEMS.registerSimpleItem("nickel_dust");
    public static final DeferredItem<Item> NICKEL_RING = ITEMS.registerSimpleItem("nickel_ring");
    public static final DeferredItem<Item> NICKEL_ROTOR = ITEMS.registerSimpleItem("nickel_rotor");
    public static final DeferredItem<Item> SILVER_INGOT = ITEMS.registerSimpleItem("silver_ingot");
    public static final DeferredItem<Item> SILVER_PLATE = ITEMS.registerSimpleItem("silver_plate");
    public static final DeferredItem<Item> SILVER_FOIL = ITEMS.registerSimpleItem("silver_foil");
    public static final DeferredItem<Item> SILVER_DUST = ITEMS.registerSimpleItem("silver_dust");
    public static final DeferredItem<Item> SILVER_RING = ITEMS.registerSimpleItem("silver_ring");
    public static final DeferredItem<Item> SILVER_ROTOR = ITEMS.registerSimpleItem("silver_rotor");
    public static final DeferredItem<Item> ZINC_INGOT = ITEMS.registerSimpleItem("zinc_ingot");
    public static final DeferredItem<Item> ZINC_PLATE = ITEMS.registerSimpleItem("zinc_plate");
    public static final DeferredItem<Item> ZINC_FOIL = ITEMS.registerSimpleItem("zinc_foil");
    public static final DeferredItem<Item> ZINC_DUST = ITEMS.registerSimpleItem("zinc_dust");
    public static final DeferredItem<Item> ZINC_RING = ITEMS.registerSimpleItem("zinc_ring");
    public static final DeferredItem<Item> ZINC_ROTOR = ITEMS.registerSimpleItem("zinc_rotor");

    public static final DeferredItem<Item> COAL_DUST = ITEMS.registerSimpleItem("coal_dust");
    public static final DeferredItem<Item> SULFUR_DUST = ITEMS.registerSimpleItem("sulfur_dust");
    public static final DeferredItem<Item> MANGANESE_DUST = ITEMS.registerSimpleItem("manganese_dust");
    public static final DeferredItem<Item> CHROMIUM_DUST = ITEMS.registerSimpleItem("chromium_dust");
    public static final DeferredItem<Item> MANGANESE_INGOT = ITEMS.registerSimpleItem("manganese_ingot");
    public static final DeferredItem<Item> CHROMIUM_INGOT = ITEMS.registerSimpleItem("chromium_ingot");
    public static final DeferredItem<Item> CHROMIUM_FOIL = ITEMS.registerSimpleItem("chromium_foil");
    public static final DeferredItem<Item> LASER_CORE = ITEMS.register("laser_core", () -> new LaserCoreItem(new Item.Properties()));
    public static final DeferredItem<Item> AIR_INTAKE = ITEMS.registerSimpleItem("air_intake");
    public static final DeferredItem<Item> RUBBER_TREE_SAP = ITEMS.registerSimpleItem("rubber_tree_sap");
    public static final DeferredItem<Item> RUBBER_BAR = ITEMS.registerSimpleItem("rubber_bar");
    public static final DeferredItem<Item> RUBBER_PLATE = ITEMS.registerSimpleItem("rubber_plate");
    public static final DeferredItem<Item> SBR_BAR = ITEMS.registerSimpleItem("styrene_butadiene_rubber_bar");
    public static final DeferredItem<Item> SBR_PLATE = ITEMS.registerSimpleItem("styrene_butadiene_rubber_plate");
    public static final DeferredItem<Item> OXYGEN_BUCKET = ITEMS.register("oxygen_bucket", () -> new GasBucketItem(ModFluids.OXYGEN.get(), new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET)));
    public static final DeferredItem<Item> NITROGEN_BUCKET = ITEMS.register("nitrogen_bucket", () -> new GasBucketItem(ModFluids.NITROGEN.get(), new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET)));
    public static final DeferredItem<Item> HYDROGEN_BUCKET = ITEMS.register("hydrogen_bucket", () -> new GasBucketItem(ModFluids.HYDROGEN.get(), new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET)));
    public static final DeferredItem<Item> XENON_BUCKET = ITEMS.register("xenon_bucket", () -> new GasBucketItem(ModFluids.XENON.get(), new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET)));
    public static final DeferredItem<Item> ARGON_BUCKET = ITEMS.register("argon_bucket", () -> new GasBucketItem(ModFluids.ARGON.get(), new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET)));
    public static final DeferredItem<Item> CHLORINE_BUCKET = ITEMS.register("chlorine_bucket", () -> new GasBucketItem(ModFluids.CHLORINE.get(), new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET)));
    public static final DeferredItem<Item> LIQUID_RUBBER_BUCKET = ITEMS.register("liquid_rubber_bucket", () -> new dev.oriontech.neoforge.fluid.StoredLiquidBucketItem(ModFluids.LIQUID_RUBBER.get(), new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET)));
    public static final DeferredItem<Item> LIQUID_GLASS_BUCKET = ITEMS.register("liquid_glass_bucket", () -> new dev.oriontech.neoforge.fluid.StoredLiquidBucketItem(ModFluids.LIQUID_GLASS.get(), new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET)));
    public static final DeferredItem<Item> LIQUID_AIR_BUCKET = ITEMS.register("liquid_air_bucket", () -> new dev.oriontech.neoforge.fluid.StoredLiquidBucketItem(ModFluids.LIQUID_AIR.get(), new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET)));
    public static final DeferredItem<Item> GLASS_DUST = ITEMS.registerSimpleItem("glass_dust");
    public static final DeferredItem<Item> GLASS_PLATE = ITEMS.registerSimpleItem("glass_plate");
    public static final DeferredItem<Item> GLASS_LENS = ITEMS.registerSimpleItem("glass_lens");
    public static final DeferredItem<Item> RAM_LENS = ITEMS.registerSimpleItem("ram_lens");
    public static final DeferredItem<Item> CPU_LENS = ITEMS.registerSimpleItem("cpu_lens");
    public static final DeferredItem<Item> NAND_LENS = ITEMS.registerSimpleItem("nand_lens");
    public static final DeferredItem<Item> PMIC_LENS = ITEMS.registerSimpleItem("pmic_lens");
    public static final DeferredItem<Item> ASIC_LENS = ITEMS.registerSimpleItem("asic_lens");
    public static final DeferredItem<Item> SOC_LENS = ITEMS.registerSimpleItem("soc_lens");
    public static final DeferredItem<Item> TIN_INGOT = ITEMS.registerSimpleItem("tin_ingot");
    public static final DeferredItem<Item> BRASS_INGOT = ITEMS.registerSimpleItem("brass_ingot");
    public static final DeferredItem<Item> BRONZE_INGOT = ITEMS.registerSimpleItem("bronze_ingot");
    public static final DeferredItem<Item> BRONZE_PLATE = ITEMS.registerSimpleItem("bronze_plate");
    public static final DeferredItem<Item> BRONZE_FOIL = ITEMS.registerSimpleItem("bronze_foil");
    public static final DeferredItem<Item> BRONZE_DUST = ITEMS.registerSimpleItem("bronze_dust");
    public static final DeferredItem<Item> BRONZE_RING = ITEMS.registerSimpleItem("bronze_ring");
    public static final DeferredItem<Item> BRONZE_ROTOR = ITEMS.registerSimpleItem("bronze_rotor");
    public static final DeferredItem<Item> STEEL_INGOT = ITEMS.registerSimpleItem("steel_ingot");
    public static final DeferredItem<Item> Q_BALL_INGOT = ITEMS.registerSimpleItem("q_ball_ingot");
    public static final DeferredItem<Item> Q_BALL_PLATE = ITEMS.registerSimpleItem("q_ball_plate");
    public static final DeferredItem<Item> Q_BALL_FOIL = ITEMS.registerSimpleItem("q_ball_foil");
    public static final DeferredItem<Item> Q_BALL_DUST = ITEMS.registerSimpleItem("q_ball_dust");
    public static final DeferredItem<Item> Q_BALL_RING = ITEMS.registerSimpleItem("q_ball_ring");
    public static final DeferredItem<Item> Q_BALL_ROTOR = ITEMS.registerSimpleItem("q_ball_rotor");
    public static final DeferredItem<Item> REFRACTORY_BRICK = ITEMS.registerSimpleItem("refractory_brick");
    public static final DeferredItem<Item> COKE = ITEMS.register("coke",()->new dev.oriontech.neoforge.coke.CokeItem(new Item.Properties()));
    public static final DeferredItem<Item> CREOSOTE_BUCKET = ITEMS.register("creosote_bucket", () ->
            new dev.oriontech.neoforge.fluid.StoredLiquidBucketItem(ModFluids.CREOSOTE.get(), new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET)));
    public static final DeferredItem<Item> COKE_OVEN_CONTROLLER = ITEMS.register("coke_oven_controller", () -> new BlockItem(ModBlocks.COKE_OVEN_CONTROLLER.get(), new Item.Properties()));
    public static final DeferredItem<Item> REFRACTORY_BRICKS = ITEMS.register("refractory_bricks",
            () -> new BlockItem(ModBlocks.REFRACTORY_BRICKS.get(), new Item.Properties()));
    public static final DeferredItem<Item> STEAM_BUCKET = ITEMS.register("steam_bucket",
            () -> new GasBucketItem(ModFluids.STEAM.get(),
                    new Item.Properties().stacksTo(1).craftRemainder(Items.BUCKET)));
    public static final DeferredItem<Item> STEAM_FURNACE_CONTROLLER_ITEM = ITEMS.register("steam_furnace_controller",
            () -> new BlockItem(ModBlocks.STEAM_FURNACE_CONTROLLER.get(), new Item.Properties()));
    public static final DeferredItem<Item> LV_CASING = ITEMS.register("lv_casing", () -> new BlockItem(ModBlocks.LV_CASING.get(), new Item.Properties()));
    public static final DeferredItem<Item> LV_HULL = ITEMS.register("lv_hull", () -> new BlockItem(ModBlocks.LV_HULL.get(), new Item.Properties()));
    public static final DeferredItem<Item> LV_ELECTROLYZER = ITEMS.register("lv_electrolyzer", () -> new BlockItem(ModBlocks.LV_ELECTROLYZER.get(), new Item.Properties()));
    public static final DeferredItem<Item> LV_CHEMICAL_REACTOR = ITEMS.register("lv_chemical_reactor", () -> new BlockItem(ModBlocks.LV_CHEMICAL_REACTOR.get(), new Item.Properties()));
    public static final DeferredItem<Item> LV_MIXER = ITEMS.register("lv_mixer", () -> new BlockItem(ModBlocks.LV_MIXER.get(), new Item.Properties()));
    public static final DeferredItem<Item> LV_ALLOY_SMELTER = ITEMS.register("lv_alloy_smelter", () -> new BlockItem(ModBlocks.LV_ALLOY_SMELTER.get(), new Item.Properties()));
    public static final DeferredItem<Item> LV_ASSEMBLER = ITEMS.register("lv_assembler", () -> new BlockItem(ModBlocks.LV_ASSEMBLER.get(), new Item.Properties()));
    public static final DeferredItem<Item> LV_ROCK_GENERATOR = ITEMS.register("lv_rock_generator", () -> new BlockItem(ModBlocks.LV_ROCK_GENERATOR.get(), new Item.Properties()));
    public static final DeferredItem<Item> LV_CRUSHER = ITEMS.register("lv_crusher", () -> new BlockItem(ModBlocks.LV_CRUSHER.get(), new Item.Properties()));
    public static final DeferredItem<Item> LV_LATHE = ITEMS.register("lv_lathe", () -> new BlockItem(ModBlocks.LV_LATHE.get(), new Item.Properties()));
    public static final DeferredItem<Item> LV_EXTRUDER = ITEMS.register("lv_extruder", () -> new BlockItem(ModBlocks.LV_EXTRUDER.get(), new Item.Properties()));
    public static final DeferredItem<Item> LV_EXTRACTOR = ITEMS.register("lv_extractor", () -> new BlockItem(ModBlocks.LV_EXTRACTOR.get(), new Item.Properties()));
    public static final DeferredItem<Item> LV_FLUID_SOLIDIFIER = ITEMS.register("lv_fluid_solidifier", () -> new BlockItem(ModBlocks.LV_FLUID_SOLIDIFIER.get(), new Item.Properties()));
    public static final DeferredItem<Item> LV_CIRCUIT_ASSEMBLER = ITEMS.register("lv_circuit_assembler", () -> new BlockItem(ModBlocks.LV_CIRCUIT_ASSEMBLER.get(), new Item.Properties()));
    public static final DeferredItem<Item> LV_BENDER = ITEMS.register("lv_bender", () -> new BlockItem(ModBlocks.LV_BENDER.get(), new Item.Properties()));
    public static final DeferredItem<Item> LV_COMPRESSOR = ITEMS.register("lv_compressor", () -> new BlockItem(ModBlocks.LV_COMPRESSOR.get(), new Item.Properties()));
    public static final DeferredItem<Item> LV_WIREMILL = ITEMS.register("lv_wiremill", () -> new BlockItem(ModBlocks.LV_WIREMILL.get(), new Item.Properties()));

    public static final DeferredItem<Item> TIN_PLATE = ITEMS.registerSimpleItem("tin_plate");
    public static final DeferredItem<Item> BRASS_PLATE = ITEMS.registerSimpleItem("brass_plate");
    public static final DeferredItem<Item> GOLD_PLATE = ITEMS.registerSimpleItem("gold_plate");
    public static final DeferredItem<Item> COPPER_PLATE = ITEMS.registerSimpleItem("copper_plate");
    public static final DeferredItem<Item> IRON_PLATE = ITEMS.registerSimpleItem("iron_plate");
    public static final DeferredItem<Item> STEEL_PLATE = ITEMS.registerSimpleItem("steel_plate");

    public static final DeferredItem<Item> TIN_FOIL = ITEMS.registerSimpleItem("tin_foil");
    public static final DeferredItem<Item> BRASS_FOIL = ITEMS.registerSimpleItem("brass_foil");
    public static final DeferredItem<Item> GOLD_FOIL = ITEMS.registerSimpleItem("gold_foil");
    public static final DeferredItem<Item> COPPER_FOIL = ITEMS.registerSimpleItem("copper_foil");
    public static final DeferredItem<Item> IRON_FOIL = ITEMS.registerSimpleItem("iron_foil");
    public static final DeferredItem<Item> STEEL_FOIL = ITEMS.registerSimpleItem("steel_foil");

    public static final DeferredItem<Item> TIN_DUST = ITEMS.registerSimpleItem("tin_dust");
    public static final DeferredItem<Item> BRASS_DUST = ITEMS.registerSimpleItem("brass_dust");
    public static final DeferredItem<Item> GOLD_DUST = ITEMS.registerSimpleItem("gold_dust");
    public static final DeferredItem<Item> COPPER_DUST = ITEMS.registerSimpleItem("copper_dust");
    public static final DeferredItem<Item> IRON_DUST = ITEMS.registerSimpleItem("iron_dust");
    public static final DeferredItem<Item> STEEL_DUST = ITEMS.registerSimpleItem("steel_dust");

    public static final DeferredItem<Item> TIN_RING = ITEMS.registerSimpleItem("tin_ring");
    public static final DeferredItem<Item> BRASS_RING = ITEMS.registerSimpleItem("brass_ring");
    public static final DeferredItem<Item> GOLD_RING = ITEMS.registerSimpleItem("gold_ring");
    public static final DeferredItem<Item> COPPER_RING = ITEMS.registerSimpleItem("copper_ring");
    public static final DeferredItem<Item> IRON_RING = ITEMS.registerSimpleItem("iron_ring");
    public static final DeferredItem<Item> STEEL_RING = ITEMS.registerSimpleItem("steel_ring");




    public static final DeferredItem<Item> TIN_ROTOR = ITEMS.registerSimpleItem("tin_rotor");
    public static final DeferredItem<Item> BRASS_ROTOR = ITEMS.registerSimpleItem("brass_rotor");
    public static final DeferredItem<Item> GOLD_ROTOR = ITEMS.registerSimpleItem("gold_rotor");
    public static final DeferredItem<Item> COPPER_ROTOR = ITEMS.registerSimpleItem("copper_rotor");
    public static final DeferredItem<Item> IRON_ROTOR = ITEMS.registerSimpleItem("iron_rotor");
    public static final DeferredItem<Item> STEEL_ROTOR = ITEMS.registerSimpleItem("steel_rotor");
    public static final DeferredItem<Item> LV_PISTON = ITEMS.registerSimpleItem("lv_piston");
    public static final DeferredItem<Item> LV_ROBOT_ARM = ITEMS.registerSimpleItem("lv_robot_arm");

    public static final DeferredItem<Item> LV_MOTOR = ITEMS.registerSimpleItem("lv_motor");
    public static final DeferredItem<Item> LV_CONVEYOR = ITEMS.registerSimpleItem("lv_conveyor");
    public static final DeferredItem<Item> LV_EMITTER = ITEMS.registerSimpleItem("lv_emitter");
    public static final DeferredItem<Item> RESISTOR = ITEMS.registerSimpleItem("resistor");
    public static final DeferredItem<Item> DIODE = ITEMS.registerSimpleItem("diode");
    public static final DeferredItem<Item> TRANSISTOR = ITEMS.registerSimpleItem("transistor");
    public static final DeferredItem<Item> CAPACITOR = ITEMS.registerSimpleItem("capacitor");
    public static final DeferredItem<Item> INDUCTOR = ITEMS.registerSimpleItem("inductor");
    public static final DeferredItem<Item> SMD_RESISTOR = ITEMS.registerSimpleItem("smd_resistor");
    public static final DeferredItem<Item> SMD_DIODE = ITEMS.registerSimpleItem("smd_diode");
    public static final DeferredItem<Item> SMD_TRANSISTOR = ITEMS.registerSimpleItem("smd_transistor");
    public static final DeferredItem<Item> SMD_CAPACITOR = ITEMS.registerSimpleItem("smd_capacitor");
    public static final DeferredItem<Item> SMD_INDUCTOR = ITEMS.registerSimpleItem("smd_inductor");
    public static final DeferredItem<Item> WOODEN_CIRCUIT_BOARD = ITEMS.registerSimpleItem("wooden_circuit_board");
    public static final DeferredItem<Item> COPPER_CLAD_LAMINATE = ITEMS.registerSimpleItem("copper_clad_laminate");
    public static final DeferredItem<Item> PLASTIC_CIRCUIT_BOARD = ITEMS.registerSimpleItem("plastic_circuit_board");
    public static final DeferredItem<Item> REINFORCED_PLASTIC_CIRCUIT_BOARD = ITEMS.registerSimpleItem("reinforced_plastic_circuit_board");
    static {
        for(String part:List.of("motor","piston","robot_arm"))ITEMS.addAlias(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(OrionTech.MOD_ID,part),
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(OrionTech.MOD_ID,"lv_"+part));
    }

    public static final DeferredItem<Item> TIN_ROD = ITEMS.registerSimpleItem("tin_rod");
    public static final DeferredItem<Item> BRASS_ROD = ITEMS.registerSimpleItem("brass_rod");
    public static final DeferredItem<Item> BRONZE_ROD = ITEMS.registerSimpleItem("bronze_rod");
    public static final DeferredItem<Item> STEEL_ROD = ITEMS.registerSimpleItem("steel_rod");
    public static final DeferredItem<Item> GOLD_ROD = ITEMS.registerSimpleItem("gold_rod");
    public static final DeferredItem<Item> COPPER_ROD = ITEMS.registerSimpleItem("copper_rod");
    public static final DeferredItem<Item> IRON_ROD = ITEMS.registerSimpleItem("iron_rod");
    public static final DeferredItem<Item> Q_BALL_ROD = ITEMS.registerSimpleItem("q_ball_rod");
    public static final DeferredItem<Item> MAGMATTER_ROD = ITEMS.registerSimpleItem("magmatter_rod");
    public static final DeferredItem<Item> NICKEL_ROD = ITEMS.registerSimpleItem("nickel_rod");
    public static final DeferredItem<Item> SILVER_ROD = ITEMS.registerSimpleItem("silver_rod");
    public static final DeferredItem<Item> ZINC_ROD = ITEMS.registerSimpleItem("zinc_rod");
    public static final DeferredItem<Item> ALUMINUM_ROD = ITEMS.registerSimpleItem("aluminum_rod");
    public static final DeferredItem<Item> INVAR_ROD = ITEMS.registerSimpleItem("invar_rod");

    public static final DeferredItem<Item> IRON_MAGNETIC_ROD = ITEMS.registerSimpleItem("iron_magnetic_rod");
    public static final DeferredItem<Item> STEEL_MAGNETIC_ROD = ITEMS.registerSimpleItem("steel_magnetic_rod");
    public static final List<DeferredItem<Item>> MATERIALS = List.of(
            BATTERY_ALLOY_INGOT, BATTERY_ALLOY_PLATE, BATTERY_ALLOY_FOIL, BATTERY_ALLOY_DUST,
            ANTIMONY_INGOT, ANTIMONY_DUST,
            OSMIRIDIUM_INGOT, OSMIRIDIUM_PLATE, OSMIRIDIUM_FOIL, OSMIRIDIUM_RING,
            OSMIRIDIUM_ROTOR, OSMIRIDIUM_DUST, OSMIRIDIUM_ROD,
            SAMARIUM_INGOT, SAMARIUM_DUST, SAMARIUM_ROD, SAMARIUM_MAGNETIC_ROD,
            NIOBIUM_INGOT, NIOBIUM_DUST, NIOBIUM_PLATE, NIOBIUM_FOIL, NIOBIUM_ROD, NIOBIUM_RING, NIOBIUM_ROTOR,
            NIOBIUM_TITANIUM_INGOT, NIOBIUM_TITANIUM_DUST, NIOBIUM_TITANIUM_PLATE, NIOBIUM_TITANIUM_FOIL,
            RHODIUM_INGOT, RHODIUM_DUST, RHODIUM_PLATE, RHODIUM_FOIL,
            RHODIUM_RING, RHODIUM_ROTOR, RHODIUM_ROD,
            PLATINUM_INGOT, PLATINUM_DUST, PLATINUM_PLATE, PLATINUM_FOIL,
            PLATINUM_RING, PLATINUM_ROTOR, PLATINUM_ROD,
            RHODIUM_PLATINUM_INGOT, RHODIUM_PLATINUM_DUST, RHODIUM_PLATINUM_PLATE, RHODIUM_PLATINUM_FOIL,
            RHODIUM_PLATINUM_RING, RHODIUM_PLATINUM_ROTOR, RHODIUM_PLATINUM_ROD,
            LEAD_TIN_BISMUTH_ALLOY_INGOT, LEAD_TIN_BISMUTH_ALLOY_DUST,
            MOLYBDENUM_CARBIDE_INGOT, MOLYBDENUM_CARBIDE_DUST,
            VANADIUM_SILICIDE_INGOT, VANADIUM_SILICIDE_DUST,
            MAGNESIUM_DIBORIDE_INGOT, MAGNESIUM_DIBORIDE_DUST,
            BISMUTH_INGOT, BISMUTH_DUST,
            PALLADIUM_INGOT, PALLADIUM_DUST, PALLADIUM_PLATE, PALLADIUM_FOIL,
            PALLADIUM_RING, PALLADIUM_ROTOR, PALLADIUM_ROD,
            GALLIUM_INGOT, GALLIUM_DUST, GALLIUM_PLATE, GALLIUM_FOIL,
            GALLIUM_RING, GALLIUM_ROTOR, GALLIUM_ROD,
            VANADIUM_INGOT, VANADIUM_DUST,
            BORON_DUST,
            ModLongDistance.ITEM_TERMINAL_ITEM, ModLongDistance.ITEM_PIPE_ITEM,
            ModLongDistance.FLUID_TERMINAL_ITEM, ModLongDistance.FLUID_PIPE_ITEM,
            ModLongDistance.INTEGRATED_TERMINAL_ITEM, ModLongDistance.INTEGRATED_PIPE_ITEM,
            VEIN_FINDER, HEAT_MONITOR,
            HOSTILE_ENTITY_DEPROGRAMMER,
            PERSONAL_SUSPENSOR,
            PERSONAL_MATTER_DISASSEMBLER,
            NOCOZOS_DELICIOUS_S3_ORANGE,
            TRASH_CAN,
            REDSTONE_CONTROLLER_MODULE, REDSTONE_CONTROL_HATCH, REDSTONE_CABLE, FIXED_REDSTONE_CABLE, REPEATER_REDSTONE_CABLE, NOT_GATE, AND_GATE, OR_GATE, XOR_GATE,
            RS_LATCH, MEMORY_TOGGLE, TIMER,
            RAINBOW_BLOCK, BLACK_HOLE, ME_INTEGRATION_MODULE, CLIPBOARD,
            STAINLESS_STEEL_INGOT, STAINLESS_STEEL_PLATE, STAINLESS_STEEL_FOIL, STAINLESS_STEEL_DUST, STAINLESS_STEEL_RING, STAINLESS_STEEL_ROTOR, STAINLESS_STEEL_ROD, ELECTRUM_INGOT, ELECTRUM_PLATE, ELECTRUM_FOIL, ELECTRUM_DUST, ELECTRUM_RING, ELECTRUM_ROTOR, ELECTRUM_ROD, COMPUTRONIUM_INGOT, COMPUTRONIUM_PLATE, COMPUTRONIUM_FOIL, COMPUTRONIUM_DUST, COMPUTRONIUM_RING, COMPUTRONIUM_ROTOR, COMPUTRONIUM_ROD, LEAD_INGOT, LEAD_PLATE, LEAD_FOIL, LEAD_DUST, LEAD_RING, LEAD_ROTOR, LEAD_ROD, SOLDER_ALLOY_INGOT, SOLDER_ALLOY_DUST, IRON_MAGNETIC_ROD, STEEL_MAGNETIC_ROD, INVAR_ROD, 
            TIN_ROD, BRASS_ROD, BRONZE_ROD, STEEL_ROD, GOLD_ROD, COPPER_ROD, IRON_ROD, Q_BALL_ROD, MAGMATTER_ROD, NICKEL_ROD, SILVER_ROD, ZINC_ROD, ALUMINUM_ROD,
            LARGE_FURNACE_CONTROLLER, ELECTRIC_BLAST_FURNACE_CONTROLLER, TMC_CONTROLLER, ALUMINUM_INGOT, ALUMINUM_PLATE, ALUMINUM_FOIL, ALUMINUM_DUST, ALUMINUM_RING, ALUMINUM_ROTOR,
            TITANIUM_INGOT, TITANIUM_PLATE, TITANIUM_FOIL, TITANIUM_DUST, TITANIUM_RING, TITANIUM_ROTOR, TITANIUM_ROD, TUNGSTEN_STEEL_INGOT, TUNGSTEN_STEEL_PLATE, TUNGSTEN_STEEL_FOIL, TUNGSTEN_STEEL_DUST, TUNGSTEN_STEEL_RING, TUNGSTEN_STEEL_ROTOR, TUNGSTEN_STEEL_ROD, TUNGSTEN_INGOT, TUNGSTEN_PLATE, TUNGSTEN_FOIL, TUNGSTEN_DUST, TUNGSTEN_RING, TUNGSTEN_ROTOR, TUNGSTEN_ROD, MOLYBDENUM_INGOT, MOLYBDENUM_PLATE, MOLYBDENUM_FOIL, MOLYBDENUM_DUST, ILMENITE_DUST, PHOSPHORUS_DUST, MOLYBDENUM_RING, MOLYBDENUM_ROTOR, MOLYBDENUM_ROD, LITHIUM_INGOT, LITHIUM_PLATE, LITHIUM_FOIL, LITHIUM_DUST, LITHIUM_RING, LITHIUM_ROTOR, LITHIUM_ROD,
            NICHROME_INGOT, NICHROME_PLATE, NICHROME_FOIL, NICHROME_DUST, NICHROME_RING, NICHROME_ROTOR, NICHROME_ROD, HOT_TITANIUM_INGOT, HOT_INCONEL_718_INGOT, CARBON_DUST, SALT_DUST, SODIUM_DUST,
            FULLERENE_DUST, ZIRCONIUM_DUST, ZIRCONIUM_INGOT,
            ALUMINA_DUST, HYDRATED_ALUMINA_DUST, ACTIVATED_ALUMINA_DUST, ZEOLITE_DUST, FLUORITE_DUST, COPPER_ZINC_ALUMINA_CATALYST,
            CALCIUM_CARBONATE_DUST, ENDER_PEARL_DUST, END_STONE_DUST, ENDER_CATALYST,
            INCONEL_718_INGOT, INCONEL_718_PLATE, INCONEL_718_FOIL, INCONEL_718_DUST, INCONEL_718_RING, INCONEL_718_ROTOR, INCONEL_718_ROD,
            HOT_CHROMOLY_STEEL_INGOT, CHROMOLY_STEEL_INGOT, CHROMOLY_STEEL_PLATE, CHROMOLY_STEEL_FOIL, CHROMOLY_STEEL_DUST, CHROMOLY_STEEL_RING, CHROMOLY_STEEL_ROTOR, CHROMOLY_STEEL_ROD,
            HOT_MAGNALIUM_INGOT, MAGNALIUM_INGOT, MAGNALIUM_PLATE, MAGNALIUM_FOIL, MAGNALIUM_DUST, MAGNALIUM_RING, MAGNALIUM_ROTOR, MAGNALIUM_ROD,
            HOT_NICKEL_ALUMINIDE_INGOT, NICKEL_ALUMINIDE_INGOT, NICKEL_ALUMINIDE_PLATE, NICKEL_ALUMINIDE_FOIL, NICKEL_ALUMINIDE_DUST, NICKEL_ALUMINIDE_RING, NICKEL_ALUMINIDE_ROTOR, NICKEL_ALUMINIDE_ROD,
            HOT_DURALUMIN_INGOT, DURALUMIN_INGOT, DURALUMIN_PLATE, DURALUMIN_FOIL, DURALUMIN_DUST, DURALUMIN_RING, DURALUMIN_ROTOR, DURALUMIN_ROD,
            HOT_TITANIUM_PALLADIUM_INGOT, TITANIUM_PALLADIUM_INGOT, TITANIUM_PALLADIUM_PLATE, TITANIUM_PALLADIUM_FOIL, TITANIUM_PALLADIUM_DUST, TITANIUM_PALLADIUM_RING, TITANIUM_PALLADIUM_ROTOR, TITANIUM_PALLADIUM_ROD,
            HOT_ALUMINUM_BRONZE_INGOT, ALUMINUM_BRONZE_INGOT, ALUMINUM_BRONZE_PLATE, ALUMINUM_BRONZE_FOIL, ALUMINUM_BRONZE_DUST, ALUMINUM_BRONZE_RING, ALUMINUM_BRONZE_ROTOR, ALUMINUM_BRONZE_ROD,
            HOT_SILUMIN_INGOT, SILUMIN_INGOT, SILUMIN_PLATE, SILUMIN_FOIL, SILUMIN_DUST, SILUMIN_RING, SILUMIN_ROTOR, SILUMIN_ROD,
            HOT_NAVAL_BRASS_INGOT, NAVAL_BRASS_INGOT, NAVAL_BRASS_PLATE, NAVAL_BRASS_FOIL, NAVAL_BRASS_DUST, NAVAL_BRASS_RING, NAVAL_BRASS_ROTOR, NAVAL_BRASS_ROD,
            HOT_MANGANESE_STEEL_INGOT, MANGANESE_STEEL_INGOT, MANGANESE_STEEL_PLATE, MANGANESE_STEEL_FOIL, MANGANESE_STEEL_DUST, MANGANESE_STEEL_RING, MANGANESE_STEEL_ROTOR, MANGANESE_STEEL_ROD,
            MAGNESIUM_INGOT, MAGNESIUM_PLATE, MAGNESIUM_FOIL, MAGNESIUM_DUST, MAGNESIUM_RING, MAGNESIUM_ROTOR, MAGNESIUM_ROD, MAGNESIUM_CHLORIDE_DUST, KANTHAL_INGOT, KANTHAL_PLATE, KANTHAL_FOIL, KANTHAL_DUST, KANTHAL_RING, KANTHAL_ROTOR, KANTHAL_ROD, GRAPHENE_INGOT, GRAPHENE_PLATE, GRAPHENE_FOIL, GRAPHENE_DUST, GRAPHENE_RING, GRAPHENE_ROTOR, GRAPHENE_ROD, NEODYMIUM_INGOT, NEODYMIUM_DUST, RAW_NEODYMIUM, NEODYMIUM_ROD, NEODYMIUM_MAGNETIC_ROD,
            SILICON_INGOT, SILICON_PLATE, SILICON_BOULE, SILICON_WAFER, SOC_CHIP, RAM_CHIP, PMIC_CHIP, NAND_CHIP, CPU_CHIP, ASIC_CHIP,
            TINY_SILICON_DUST, SILICON_DUST, POLYTETRAFLUOROETHYLENE_BAR, POLYTETRAFLUOROETHYLENE_PLATE, POLYTETRAFLUOROETHYLENE_FOIL, POLYETHYLENE_BAR, POLYETHYLENE_PLATE, POLYPROPYLENE_BAR, POLYPROPYLENE_FOIL, POLYPROPYLENE_PLATE, POLYETHYLENE_FOIL,
            HEATPROOF_CASING, CUPRONICKEL_COIL, KANTHAL_COIL, NICHROME_COIL,
            MAGMATTER_INGOT, MAGMATTER_PLATE, MAGMATTER_FOIL, MAGMATTER_DUST, MAGMATTER_RING, MAGMATTER_ROTOR,
            CUPRONICKEL_INGOT, CUPRONICKEL_PLATE, CUPRONICKEL_FOIL, CUPRONICKEL_DUST, INVAR_INGOT, INVAR_PLATE, INVAR_DUST, NICKEL_INGOT, NICKEL_PLATE, NICKEL_FOIL, NICKEL_DUST, NICKEL_RING, NICKEL_ROTOR, SILVER_INGOT, SILVER_PLATE, SILVER_FOIL, SILVER_DUST, SILVER_RING, SILVER_ROTOR, ZINC_INGOT, ZINC_PLATE, ZINC_FOIL, ZINC_DUST, ZINC_RING, ZINC_ROTOR,
            COAL_DUST, SULFUR_DUST, MANGANESE_DUST, CHROMIUM_DUST, MANGANESE_INGOT, CHROMIUM_INGOT, CHROMIUM_FOIL, LASER_CORE, AIR_INTAKE, GLASS_DUST, GLASS_PLATE, GLASS_LENS,
            RAM_LENS, CPU_LENS, NAND_LENS, PMIC_LENS, ASIC_LENS, SOC_LENS,
            RUBBER_TREE_SAP, RUBBER_BAR, RUBBER_PLATE, SBR_BAR, SBR_PLATE,
            OXYGEN_BUCKET, NITROGEN_BUCKET, HYDROGEN_BUCKET, ARGON_BUCKET, XENON_BUCKET, CHLORINE_BUCKET, LIQUID_RUBBER_BUCKET, LIQUID_GLASS_BUCKET, LIQUID_AIR_BUCKET,
            COKE, CREOSOTE_BUCKET, COKE_OVEN_CONTROLLER,
            Q_BALL_INGOT, Q_BALL_PLATE, Q_BALL_FOIL, Q_BALL_DUST, Q_BALL_RING, Q_BALL_ROTOR,
            BRONZE_INGOT, BRONZE_PLATE, BRONZE_FOIL, BRONZE_DUST, BRONZE_RING, BRONZE_ROTOR,
            TIN_INGOT, BRASS_INGOT, STEEL_INGOT, REFRACTORY_BRICK, REFRACTORY_BRICKS,
            STEAM_BUCKET, STEAM_FURNACE_CONTROLLER_ITEM,
            LV_CASING, LV_HULL, LV_BENDER, LV_COMPRESSOR, LV_WIREMILL, LV_ELECTROLYZER, LV_CHEMICAL_REACTOR, LV_MIXER, LV_ALLOY_SMELTER, LV_ASSEMBLER, LV_CRUSHER, LV_ROCK_GENERATOR, LV_LATHE, LV_EXTRUDER, LV_EXTRACTOR, LV_FLUID_SOLIDIFIER, LV_CIRCUIT_ASSEMBLER,
            TIN_PLATE, BRASS_PLATE, GOLD_PLATE, COPPER_PLATE, IRON_PLATE, STEEL_PLATE,
            TIN_FOIL, BRASS_FOIL, GOLD_FOIL, COPPER_FOIL, IRON_FOIL, STEEL_FOIL,
            TIN_DUST, BRASS_DUST, GOLD_DUST, COPPER_DUST, IRON_DUST, STEEL_DUST,
            TIN_RING, BRASS_RING, GOLD_RING, COPPER_RING, IRON_RING, STEEL_RING,
            TIN_ROTOR, BRASS_ROTOR, GOLD_ROTOR, COPPER_ROTOR, IRON_ROTOR, STEEL_ROTOR,
            LV_PISTON, LV_ROBOT_ARM, LV_MOTOR, LV_CONVEYOR, LV_EMITTER,
            RESISTOR, DIODE, TRANSISTOR, CAPACITOR, INDUCTOR,
            SMD_RESISTOR, SMD_DIODE, SMD_TRANSISTOR, SMD_CAPACITOR, SMD_INDUCTOR,
            WOODEN_CIRCUIT_BOARD, COPPER_CLAD_LAMINATE, PLASTIC_CIRCUIT_BOARD, REINFORCED_PLASTIC_CIRCUIT_BOARD);

    private static Component orangeTooltip(String key) {
        return Component.translatable("tooltip.orionstech.s3_orange." + key)
                .withStyle(style -> style.withColor(ChatFormatting.GRAY).withItalic(false));
    }

    private ModItems() {
    }
}

















