package dev.oriontech.neoforge.client;

import dev.oriontech.common.OrionTech;
import dev.kmutliblock.client.CasingCamouflageModel;
import dev.kmutliblock.registry.ApiContent;
import dev.oriontech.neoforge.substation.Substation;
import dev.oriontech.neoforge.substation.client.SubstationScreen;
import dev.oriontech.neoforge.registry.ModItems;
import dev.oriontech.neoforge.registry.ModRotors;
import dev.oriontech.neoforge.material.MetalTints;
import dev.oriontech.neoforge.registry.ModMetalStorage;
import dev.oriontech.neoforge.client.SteamFurnaceScreen;
import dev.oriontech.neoforge.client.SingleMachineScreen;
import dev.oriontech.neoforge.registry.ModMenus;
import dev.oriontech.neoforge.registry.ModPipes;
import dev.oriontech.neoforge.registry.ModUpperTiers;
import dev.oriontech.neoforge.registry.ModMvMachines;
import dev.oriontech.neoforge.registry.ModHvParts;
import net.minecraft.client.color.item.ItemColor;
import dev.oriontech.neoforge.pressure.Pressure;
import dev.oriontech.neoforge.heat.Heat;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** 클라이언트 전용 재료 아이템 색상과 크리에이티브 탭을 설정한다. */
@EventBusSubscriber(modid = OrionTech.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class OrionTechClientEvents {
    @SubscribeEvent public static void moduleFaceModel(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional event){
        PipePortModel.register(event);
        event.register(MachineModuleModel.MODEL);
        event.register(MachineModuleModel.REDSTONE);
    }
    private static final int WHITE = 0xFFFFFFFF;
    // ItemColor requires ARGB: preserve opaque sprite pixels with alpha FF.
    private static final int TIN_TINT = dev.oriontech.neoforge.material.MetalTints.TIN;
    private static final int BRASS_TINT = dev.oriontech.neoforge.material.MetalTints.BRASS;
    private static final int GOLD_TINT = 0xFFF2CC35;
    private static final int COPPER_TINT = 0xFFD47A45;
    private static final int IRON_TINT = dev.oriontech.neoforge.material.MetalTints.IRON;
    private static final int STEEL_TINT = dev.oriontech.neoforge.material.MetalTints.STEEL;
    private static final int DIAMOND_TINT = 0xFF5DE2D1;

    private OrionTechClientEvents() {
    }

    @SubscribeEvent
    public static void registerItemColors(RegisterColorHandlersEvent.Item event) { event.register((stack,index)->index==0?dev.oriontech.neoforge.material.MetalTints.ALUMINUM:WHITE,dev.oriontech.neoforge.registry.ModFluidDrill.ITEM.get()); for(var p:dev.oriontech.neoforge.registry.ModPetroleum.PRODUCTS)event.register(new net.neoforged.neoforge.client.model.DynamicFluidContainerModel.Colors(),p.bucket().get()); event.register((stack,index)->index==0?dev.oriontech.neoforge.material.MetalTints.ALUMINUM:WHITE,dev.oriontech.neoforge.registry.ModTower.ITEM.get());
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.STEEL),dev.oriontech.neoforge.registry.ModLongDistance.ITEM_TERMINAL_ITEM.get(),dev.oriontech.neoforge.registry.ModLongDistance.ITEM_PIPE_ITEM.get());
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.ALUMINUM),dev.oriontech.neoforge.registry.ModLongDistance.FLUID_TERMINAL_ITEM.get(),dev.oriontech.neoforge.registry.ModLongDistance.FLUID_PIPE_ITEM.get());
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.STAINLESS_STEEL),dev.oriontech.neoforge.registry.ModLongDistance.INTEGRATED_TERMINAL_ITEM.get(),dev.oriontech.neoforge.registry.ModLongDistance.INTEGRATED_PIPE_ITEM.get());
        for(var wire:dev.gridengineering.registry.ModContent.wireItems())if(dev.oriontech.neoforge.registry.ModHvParts.needsCustomWireTint(wire.getId().getPath()))event.register(solidTint(dev.oriontech.neoforge.registry.ModHvParts.wireTint(wire.getId().getPath())),wire.get());
        event.register(solidTint(dev.oriontech.neoforge.registry.ModOreProcessing.source("redstone").tint()),dev.oriontech.neoforge.registry.ModOreProcessing.RAW_REDSTONE.get());
        for(var form:dev.oriontech.neoforge.registry.ModOreProcessing.FORMS)event.register((stack,index)->index==0?form.ore().tint():WHITE,form.item().get());
        for(var ore:dev.oriontech.neoforge.registry.ModPlanetOres.ORES)
            event.register((stack,index)->index==0?ore.tint():WHITE,ore.item().get());
        for(var ore:dev.oriontech.neoforge.registry.ModOres.ORES)event.register((stack,index)->index==0?ore.tint():WHITE,ore.stoneItem().get(),ore.deepslateItem().get(),ore.raw().get(),ore.crushed().get());
        for(var hatch:dev.oriontech.neoforge.registry.ModBronzeHatches.HATCHES)event.register((stack,index)->index==0?dev.oriontech.neoforge.material.MetalTints.BRONZE:WHITE,hatch.item().get());
        // GE는 면별 0~5와 인벤토리 6을 사용하므로 모든 틴트 인덱스에 재질색을 준다.
        for(var wire:dev.oriontech.neoforge.registry.ModWires.WIRES)event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.CUPRONICKEL),wire.item().get());
        for(var wire:dev.oriontech.neoforge.registry.ModWires.SILVER_WIRES)event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.SILVER),wire.item().get());
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.POLYTETRAFLUOROETHYLENE), ModItems.POLYTETRAFLUOROETHYLENE_BAR.get(), ModItems.POLYTETRAFLUOROETHYLENE_PLATE.get(), ModItems.POLYTETRAFLUOROETHYLENE_FOIL.get());
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.POLYPROPYLENE), ModItems.POLYPROPYLENE_BAR.get(), ModItems.POLYPROPYLENE_PLATE.get(), ModItems.POLYPROPYLENE_FOIL.get());
        for(var frame:dev.oriontech.neoforge.registry.ModFrames.FRAMES)event.register(solidTint(frame.tint()),frame.item().get());
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.INCONEL_718),ModItems.TMC_CONTROLLER.get());
        event.register((stack,index)->heatPipeTint(index), Heat.PIPE.get());
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.CHROMOLY_STEEL),Pressure.PIPE_ITEM.get(),dev.oriontech.neoforge.registry.ModAirCompressor.ITEM.get());
        ModRotors.ROTORS.forEach((material, rotor) -> event.register(solidTint(material.tint), rotor.get()));
        event.register((stack, index) -> index == 1 ? MetalTints.MAGNALIUM : MetalTints.STAINLESS_STEEL, dev.oriontech.neoforge.registry.ModLargeGasTurbine.ITEM.get());
        event.register((stack, index) -> index == 1 ? MetalTints.NICKEL_ALUMINIDE : MetalTints.TITANIUM, dev.oriontech.neoforge.registry.ModLargeCombustionTurbine.ITEM.get());
        for(var casing:dev.oriontech.neoforge.registry.ModSolidCasings.CASINGS)event.register((stack,index)->casing.color(index),casing.item().get());
        for(var drill:dev.oriontech.neoforge.registry.ModMineralDrills.DRILLS)event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.STEEL),drill.item().get());
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.INVAR),ModItems.INVAR_ROD.get());
        for(var material:dev.oriontech.neoforge.registry.ModMachineTools.MATERIALS){
            event.register(solidTint(material.tint()),material.wrench().get());
            event.register((stack,index)->index==1?material.tint():WHITE,material.hammer().get(),material.wireCutter().get());
        }
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.STAINLESS_STEEL), ModItems.STAINLESS_STEEL_INGOT.get(), ModItems.STAINLESS_STEEL_PLATE.get(), ModItems.STAINLESS_STEEL_FOIL.get(), ModItems.STAINLESS_STEEL_DUST.get(), ModItems.STAINLESS_STEEL_RING.get(), ModItems.STAINLESS_STEEL_ROTOR.get(), ModItems.STAINLESS_STEEL_ROD.get());
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.ELECTRUM), ModItems.ELECTRUM_INGOT.get(), ModItems.ELECTRUM_PLATE.get(), ModItems.ELECTRUM_FOIL.get(), ModItems.ELECTRUM_DUST.get(), ModItems.ELECTRUM_RING.get(), ModItems.ELECTRUM_ROTOR.get(), ModItems.ELECTRUM_ROD.get());
        for(var part:dev.oriontech.neoforge.registry.ModHvParts.PARTS)event.register((stack,index)->dev.oriontech.neoforge.registry.ModHvParts.tint(part.id(),index),part.item().get());
        event.register(solidTint(0xFF383838),ModItems.RUBBER_BAR.get(),ModItems.RUBBER_PLATE.get());
        event.register(solidTint(dev.oriontech.neoforge.registry.ModPetroleum.SBR.color()),ModItems.SBR_BAR.get(),ModItems.SBR_PLATE.get());
        for(var metal:dev.oriontech.neoforge.registry.ModMoltenMetals.METALS)event.register(new net.neoforged.neoforge.client.model.DynamicFluidContainerModel.Colors(),metal.bucket().get());
        event.register((stack,index)->index==0?IRON_TINT:WHITE, ModItems.IRON_MAGNETIC_ROD.get());
        event.register((stack,index)->index==0?STEEL_TINT:WHITE, ModItems.STEEL_MAGNETIC_ROD.get());
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.ALUMINUM),ModItems.ALUMINUM_INGOT.get(),ModItems.ALUMINUM_PLATE.get(),ModItems.ALUMINUM_FOIL.get(),ModItems.ALUMINUM_DUST.get(),ModItems.ALUMINUM_RING.get(),ModItems.ALUMINUM_ROTOR.get(), ModItems.ALUMINUM_ROD.get());
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.LEAD),ModItems.LEAD_INGOT.get(),ModItems.LEAD_PLATE.get(),ModItems.LEAD_FOIL.get(),ModItems.LEAD_DUST.get(),ModItems.LEAD_RING.get(),ModItems.LEAD_ROTOR.get(),ModItems.LEAD_ROD.get());
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.SOLDER_ALLOY),ModItems.SOLDER_ALLOY_INGOT.get(),ModItems.SOLDER_ALLOY_DUST.get());
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.SILICON),ModItems.SILICON_INGOT.get(),ModItems.SILICON_PLATE.get(),ModItems.TINY_SILICON_DUST.get(),ModItems.SILICON_DUST.get());
        event.register((stack,index)->index==0?dev.oriontech.neoforge.material.MetalTints.CUPRONICKEL:WHITE,ModItems.CUPRONICKEL_COIL.get());
        event.register((stack,index)->index==0?dev.oriontech.neoforge.material.MetalTints.KANTHAL:WHITE,ModItems.KANTHAL_COIL.get());
        event.register((stack,index)->index==0?dev.oriontech.neoforge.material.MetalTints.NICHROME:WHITE,ModItems.NICHROME_COIL.get());
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.CUPRONICKEL), ModItems.CUPRONICKEL_INGOT.get(), ModItems.CUPRONICKEL_PLATE.get(), ModItems.CUPRONICKEL_FOIL.get(), ModItems.CUPRONICKEL_DUST.get());
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.INVAR), ModItems.INVAR_INGOT.get(), ModItems.INVAR_PLATE.get(), ModItems.INVAR_DUST.get());
        event.register((stack,index)->index==0?dev.oriontech.neoforge.material.MetalTints.COMPUTRONIUM:WHITE, ModItems.COMPUTRONIUM_INGOT.get(),ModItems.COMPUTRONIUM_PLATE.get(),ModItems.COMPUTRONIUM_FOIL.get(),ModItems.COMPUTRONIUM_DUST.get(),ModItems.COMPUTRONIUM_RING.get(),ModItems.COMPUTRONIUM_ROTOR.get(),ModItems.COMPUTRONIUM_ROD.get());
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.NICKEL), ModItems.NICKEL_INGOT.get(), ModItems.NICKEL_PLATE.get(), ModItems.NICKEL_FOIL.get(), ModItems.NICKEL_DUST.get(), ModItems.NICKEL_RING.get(), ModItems.NICKEL_ROTOR.get(), ModItems.NICKEL_ROD.get());
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.SILVER), ModItems.SILVER_INGOT.get(), ModItems.SILVER_PLATE.get(), ModItems.SILVER_FOIL.get(), ModItems.SILVER_DUST.get(), ModItems.SILVER_RING.get(), ModItems.SILVER_ROTOR.get(), ModItems.SILVER_ROD.get());
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.ZINC), ModItems.ZINC_INGOT.get(), ModItems.ZINC_PLATE.get(), ModItems.ZINC_FOIL.get(), ModItems.ZINC_DUST.get(), ModItems.ZINC_RING.get(), ModItems.ZINC_ROTOR.get(), ModItems.ZINC_ROD.get());
        event.register(solidTint(0xFF343434), ModItems.COAL_DUST.get());
        event.register(solidTint(0xFFE5D452), ModItems.SULFUR_DUST.get());
        for(var metal:ModMetalStorage.METALS)event.register((stack,index)->index==0?metal.tint():WHITE,metal.item().get());
        event.register(new net.neoforged.neoforge.client.model.DynamicFluidContainerModel.Colors(),ModItems.CREOSOTE_BUCKET.get(), ModItems.LIQUID_RUBBER_BUCKET.get(), ModItems.OXYGEN_BUCKET.get(), ModItems.NITROGEN_BUCKET.get(), ModItems.HYDROGEN_BUCKET.get(), ModItems.ARGON_BUCKET.get(), ModItems.XENON_BUCKET.get(), ModItems.CHLORINE_BUCKET.get());
        event.register(new net.neoforged.neoforge.client.model.DynamicFluidContainerModel.Colors(),ModItems.LIQUID_GLASS_BUCKET.get());
        event.register(new net.neoforged.neoforge.client.model.DynamicFluidContainerModel.Colors(),ModItems.LIQUID_AIR_BUCKET.get());
        event.register(solidTint(0xFFDDF7F7),ModItems.GLASS_DUST.get(),ModItems.GLASS_PLATE.get());
        event.register(solidTint(dev.oriontech.neoforge.material.MetalTints.Q_BALL), ModItems.Q_BALL_INGOT.get(), ModItems.Q_BALL_PLATE.get(),
                ModItems.Q_BALL_FOIL.get(), ModItems.Q_BALL_DUST.get(), ModItems.Q_BALL_RING.get(), ModItems.Q_BALL_ROTOR.get(), ModItems.Q_BALL_ROD.get());
        event.register(solidTint(dev.oriontech.neoforge.pipe.PipeMaterial.BRONZE.color()),
                ModItems.BRONZE_INGOT.get(), ModItems.BRONZE_PLATE.get(), ModItems.BRONZE_FOIL.get(),
                ModItems.BRONZE_DUST.get(), ModItems.BRONZE_RING.get(), ModItems.BRONZE_ROTOR.get(), ModItems.BRONZE_ROD.get());
        for (var block : dev.oriontech.neoforge.registry.ModPipes.BLOCKS) {
            event.register((stack, index) -> pipeTint(block.get(), index), block.get().asItem());
        }
        event.register(solidTint(TIN_TINT),
                ModItems.TIN_INGOT.get(), ModItems.TIN_PLATE.get(),
                ModItems.TIN_FOIL.get(), ModItems.TIN_DUST.get(), ModItems.TIN_RING.get(), ModItems.TIN_ROTOR.get(), ModItems.TIN_ROD.get());
        event.register(solidTint(BRASS_TINT),
                ModItems.BRASS_INGOT.get(), ModItems.BRASS_PLATE.get(),
                ModItems.BRASS_FOIL.get(), ModItems.BRASS_DUST.get(), ModItems.BRASS_RING.get(), ModItems.BRASS_ROTOR.get(), ModItems.BRASS_ROD.get());
        event.register(solidTint(GOLD_TINT),
                ModItems.GOLD_PLATE.get(), ModItems.GOLD_FOIL.get(), ModItems.GOLD_DUST.get(),
                ModItems.GOLD_RING.get(), ModItems.GOLD_ROTOR.get(), ModItems.GOLD_ROD.get());
        event.register(solidTint(COPPER_TINT),
                ModItems.COPPER_PLATE.get(), ModItems.COPPER_FOIL.get(), ModItems.COPPER_DUST.get(),
                ModItems.COPPER_RING.get(), ModItems.COPPER_ROTOR.get(), ModItems.COPPER_ROD.get());
        event.register(solidTint(IRON_TINT),
                ModItems.IRON_PLATE.get(), ModItems.IRON_FOIL.get(), ModItems.IRON_DUST.get(),
                ModItems.IRON_RING.get(), ModItems.IRON_ROTOR.get(), ModItems.IRON_ROD.get());
        event.register(solidTint(STEEL_TINT),
                ModItems.STEEL_INGOT.get(), ModItems.STEEL_PLATE.get(),
                ModItems.STEEL_FOIL.get(), ModItems.STEEL_DUST.get(), ModItems.STEEL_RING.get(), ModItems.STEEL_ROTOR.get(), ModItems.STEEL_ROD.get());
        for(var part:dev.oriontech.neoforge.registry.ModMvMachines.PARTS)event.register((stack,index)->dev.oriontech.neoforge.registry.ModMvMachines.tint(part.kind(),index),part.item().get());
        event.register(OrionTechClientEvents::motorLayerTint, ModPipes.PUMPS.get(0).get());
        event.register((stack,index)->ModMvMachines.tint(ModMvMachines.PartKind.MOTOR,index),ModPipes.PUMPS.get(1).get());
        event.register((stack,index)->ModHvParts.tint("motor",index),ModPipes.PUMPS.get(2).get());
        for(var part:ModUpperTiers.PARTS)if(part.kind().equals("motor"))
            event.register((stack,index)->ModUpperTiers.tint(part,index),ModPipes.PUMPS.get(part.tier().ordinal()).get());
        event.register(OrionTechClientEvents::motorLayerTint,
                ModItems.LV_MOTOR.get(), ModItems.LV_PISTON.get(), ModItems.LV_ROBOT_ARM.get());
        event.register((stack, index) -> switch (index) {
            case 0 -> STEEL_TINT;
            case 2 -> COPPER_TINT;
            default -> WHITE;
        }, ModItems.LV_CONVEYOR.get());
        event.register((stack, index) -> switch (index) {
            case 0 -> STEEL_TINT;
            case 2 -> DIAMOND_TINT;
            default -> WHITE;
        }, ModItems.LV_EMITTER.get());
    }

    @SubscribeEvent
    public static void isolatorItemColor(RegisterColorHandlersEvent.Item event) {
        event.register((stack, index) -> 0xFF000000, dev.oriontech.neoforge.isolator.CausalIsolator.ITEM.get());
    }

    @SubscribeEvent
    public static void isolatorBlockColor(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, index) -> 0xFF000000, dev.oriontech.neoforge.isolator.CausalIsolator.BLOCK.get());
    }

    @SubscribeEvent
    public static void registerPrecisionLensColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tintIndex) -> tintIndex == 0
                        ? PrecisionLensColors.forItem(stack.getItem()) : WHITE,
                ModItems.RAM_LENS.get(), ModItems.CPU_LENS.get(), ModItems.NAND_LENS.get(),
                ModItems.PMIC_LENS.get(), ModItems.ASIC_LENS.get(), ModItems.SOC_LENS.get());
    }

    @SubscribeEvent
    public static void registerPipeColors(RegisterColorHandlersEvent.Block event) { event.register((state,level,pos,index)->index==0?dev.oriontech.neoforge.material.MetalTints.ALUMINUM:WHITE,dev.oriontech.neoforge.registry.ModFluidDrill.BLOCK.get()); event.register((state,level,pos,index)->index==0?dev.oriontech.neoforge.material.MetalTints.ALUMINUM:WHITE,dev.oriontech.neoforge.registry.ModTower.BLOCK.get()); event.register((state,level,pos,index)->index==0?dev.oriontech.neoforge.registry.ModSulfurOre.TINT:WHITE,dev.oriontech.neoforge.registry.ModSulfurOre.STONE.get(),dev.oriontech.neoforge.registry.ModSulfurOre.DEEPSLATE.get()); event.register((state,level,pos,index)->index==0?dev.oriontech.neoforge.material.MetalTints.BRONZE:WHITE,dev.oriontech.neoforge.pump.Pump.BLOCK.get());
        int steel=dev.oriontech.neoforge.material.MetalTints.STEEL,aluminum=dev.oriontech.neoforge.material.MetalTints.ALUMINUM;
        event.register((state,level,pos,index)->index==0?steel:WHITE,dev.oriontech.neoforge.registry.ModLongDistance.ITEM_TERMINAL.get(),dev.oriontech.neoforge.registry.ModLongDistance.ITEM_PIPE.get());
        event.register((state,level,pos,index)->index==0?aluminum:WHITE,dev.oriontech.neoforge.registry.ModLongDistance.FLUID_TERMINAL.get(),dev.oriontech.neoforge.registry.ModLongDistance.FLUID_PIPE.get());
        event.register((state,level,pos,index)->index==0?dev.oriontech.neoforge.material.MetalTints.STAINLESS_STEEL:WHITE,dev.oriontech.neoforge.registry.ModLongDistance.INTEGRATED_TERMINAL.get(),dev.oriontech.neoforge.registry.ModLongDistance.INTEGRATED_PIPE.get());
        for(var pipe:dev.oriontech.neoforge.registry.ModItemPipes.PIPES)event.register((state,level,pos,index)->itemPipeTint(pipe.material().color(),index),pipe.block().get());
        for(var wire:dev.gridengineering.registry.ModContent.wireItems())if(dev.oriontech.neoforge.registry.ModHvParts.needsCustomWireTint(wire.getId().getPath()))event.register((state,level,pos,index)->dev.oriontech.neoforge.registry.ModHvParts.wireTint(wire.getId().getPath()),wire.get().getBlock());
        for(var ore:dev.oriontech.neoforge.registry.ModPlanetOres.ORES)
            event.register((state,level,pos,index)->index==0?ore.tint():WHITE,ore.block().get());
        for(var ore:dev.oriontech.neoforge.registry.ModOres.ORES)event.register((state,level,pos,index)->index==0?ore.tint():WHITE,ore.stone().get(),ore.deepslate().get());
        int bronze=dev.oriontech.neoforge.material.MetalTints.BRONZE;
        for(var hatch:dev.oriontech.neoforge.registry.ModBronzeHatches.HATCHES)event.register((state,level,pos,index)->casingCamouflageTint(level,pos,index,index==0?bronze:WHITE),hatch.block().get());
        for(var entry:dev.oriontech.neoforge.me.MeHatches.ENTRIES)event.register((state,level,pos,index)->casingCamouflageTint(level,pos,index,WHITE),entry.block().get());
        registerCamouflagedHatchTints(event);
        for(var wire:dev.oriontech.neoforge.registry.ModWires.WIRES)event.register((state,level,pos,index)->dev.oriontech.neoforge.material.MetalTints.CUPRONICKEL,wire.block().get());
        for(var wire:dev.oriontech.neoforge.registry.ModWires.SILVER_WIRES)event.register((state,level,pos,index)->dev.oriontech.neoforge.material.MetalTints.SILVER,wire.block().get());
        for(var frame:dev.oriontech.neoforge.registry.ModFrames.FRAMES)event.register((state,level,pos,index)->frame.tint(),frame.block().get());
        event.register((state,level,pos,index)->dev.oriontech.neoforge.material.MetalTints.INCONEL_718,dev.oriontech.neoforge.registry.ModBlocks.TMC_CONTROLLER.get());
        event.register((s,l,pos,i)->dev.oriontech.neoforge.material.MetalTints.CHROMOLY_STEEL,Pressure.PIPE.get(),dev.oriontech.neoforge.registry.ModAirCompressor.BLOCK.get());
        event.register((s,l,pos,i)->casingCamouflageTint(l,pos,i,WHITE),Heat.HATCH.get(), dev.spacedcore.registry.NFContent.SNET_HATCH.get(), dev.oriontech.neoforge.registry.ModDataBank.INPUT.get(), dev.oriontech.neoforge.registry.ModDataBank.OUTPUT.get(),
                dev.oriontech.neoforge.me.MeHatches.ACTIVE_MODULE.get());
        event.register((s,l,pos,i)->heatPipeTint(i), Heat.PIPE.get());
        for(var port:Pressure.PORTS)event.register((s,l,pos,i)->casingCamouflageTint(l,pos,i,WHITE),port.block().get());
        event.register((state, level, pos, index) -> index == 1 ? MetalTints.MAGNALIUM : MetalTints.STAINLESS_STEEL,
                dev.oriontech.neoforge.registry.ModLargeGasTurbine.BLOCK.get());
        event.register((state, level, pos, index) -> index == 1 ? MetalTints.NICKEL_ALUMINIDE : MetalTints.TITANIUM,
                dev.oriontech.neoforge.registry.ModLargeCombustionTurbine.BLOCK.get());
        for (var holder : ModRotors.HOLDERS.values()) {
            event.register((state, level, pos, index) -> index == 1 ? MetalTints.MAGNALIUM : MetalTints.STAINLESS_STEEL, holder.get());
        }
        for(var casing:dev.oriontech.neoforge.registry.ModSolidCasings.CASINGS)event.register((state,level,pos,index)->casing.color(index),casing.block().get());
        for(var drill:dev.oriontech.neoforge.registry.ModMineralDrills.DRILLS)event.register((state,level,pos,index)->index==0?dev.oriontech.neoforge.material.MetalTints.STEEL:WHITE,drill.block().get());
        event.register((state,level,pos,index)->index==0?dev.oriontech.neoforge.material.MetalTints.CUPRONICKEL:WHITE,dev.oriontech.neoforge.registry.ModBlocks.CUPRONICKEL_COIL.get());
        event.register((state,level,pos,index)->index==0?dev.oriontech.neoforge.material.MetalTints.KANTHAL:WHITE,dev.oriontech.neoforge.registry.ModBlocks.KANTHAL_COIL.get());
        event.register((state,level,pos,index)->index==0?dev.oriontech.neoforge.material.MetalTints.NICHROME:WHITE,dev.oriontech.neoforge.registry.ModBlocks.NICHROME_COIL.get());
        for(var metal:ModMetalStorage.METALS)event.register((state,level,pos,index)->metal.name().equals("graphene")?WHITE:metal.tint(),metal.block().get());
        for (var block : dev.oriontech.neoforge.registry.ModPipes.BLOCKS) {
            event.register((state, level, pos, index) -> pipeTint(block.get(), index), block.get());
        }
    }

    /** 카모 모델의 쿼드는 해치 상태로 색을 조회하므로 케이싱 블록의 틴트를 직접 위임한다. */
    private static void registerCamouflagedHatchTints(RegisterColorHandlersEvent.Block event) {
        event.register((state,level,pos,index)->casingCamouflageTint(level,pos,index,WHITE),
                dev.oriontech.neoforge.registry.ModBlocks.REDSTONE_CONTROL_HATCH.get(), dev.oriontech.neoforge.registry.ModDronePort.HATCH.get());
        for(var block:ApiContent.ITEM_INPUT_BUSES.values())event.register((state,level,pos,index)->casingCamouflageTint(level,pos,index,WHITE),block.get());
        for(var block:ApiContent.SUPER_ITEM_BUSES)event.register((state,level,pos,index)->casingCamouflageTint(level,pos,index,WHITE),block.get());
        for(var block:ApiContent.SUPER_FLUID_HATCHES)event.register((state,level,pos,index)->casingCamouflageTint(level,pos,index,WHITE),block.get());
        for(var block:ApiContent.ITEM_OUTPUT_BUSES.values())event.register((state,level,pos,index)->casingCamouflageTint(level,pos,index,WHITE),block.get());
        for(var block:ApiContent.ALL_ENERGY_INPUT_HATCHES)event.register((state,level,pos,index)->casingCamouflageTint(level,pos,index,WHITE),block.get());
        for(var block:ApiContent.ALL_ENERGY_OUTPUT_HATCHES)event.register((state,level,pos,index)->casingCamouflageTint(level,pos,index,WHITE),block.get());
        for(var block:ApiContent.FLUID_INPUT_HATCHES.values())event.register((state,level,pos,index)->casingCamouflageTint(level,pos,index,WHITE),block.get());
        for(var block:ApiContent.FLUID_OUTPUT_HATCHES.values())event.register((state,level,pos,index)->casingCamouflageTint(level,pos,index,WHITE),block.get());
        for(var block:ApiContent.PARALLEL_HATCHES.values())event.register((state,level,pos,index)->casingCamouflageTint(level,pos,index,WHITE),block.get());
    }

    private static int casingCamouflageTint(net.minecraft.world.level.BlockAndTintGetter level,
                                             net.minecraft.core.BlockPos pos,int tintIndex,int fallback) {
        if(level==null||pos==null)return fallback;
        var casing=CasingCamouflageModel.hatchCasing(level,pos);
        return casing==null?fallback:Minecraft.getInstance().getBlockColors().getColor(casing,level,pos,tintIndex);
    }

    private static int pipeTint(dev.oriontech.neoforge.pipe.PipeBlock block, int index) {
        return switch (index) {
            case 1 -> 0xFFFF6666; // 저장값 INPUT: 탱크에서 파이프로 출력
            case 2 -> 0xFF66FF66; // 저장값 OUTPUT: 파이프에서 탱크로 입력
            default -> block.material.color();
        };
    }
    @SubscribeEvent
    public static void isolatorModel(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult event) {
        CausalIsolatorModel.bake(event);
    }

    @SubscribeEvent
    public static void bronzeHatchModels(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult event){
        var ports = new PipePortModel.Bakery(event);
        event.getModels().replaceAll((id,model)->{
            if(!id.id().getNamespace().equals("orionstech")||id.getVariant().equals("inventory"))return model;
            String path=id.id().getPath();
            if(path.startsWith("block/"))path=path.substring("block/".length());
            var block=net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(id.id());
            if(block instanceof dev.oriontech.neoforge.optical.OpticalDataCable) return ports.wrap(PipePortModel.OPTICAL,model);
            if(block instanceof dev.oriontech.neoforge.pipe.PipeBlock pipe) return ports.wrap(pipe.size.id,model);
            if(block instanceof dev.oriontech.neoforge.itempipe.ItemPipeBlock pipe) return ports.wrap(pipe.size.id,model);
            if(block instanceof dev.oriontech.neoforge.block.SingleMachineBlock
                    || block instanceof dev.oriontech.neoforge.generator.GeneratorBlock
                    || block instanceof dev.oriontech.neoforge.superstorage.SuperChestBlock
                    || block instanceof dev.oriontech.neoforge.superstorage.SuperTankBlock)
                return new MachineModuleModel(model,event.getModels().get(MachineModuleModel.MODEL),event.getModels().get(MachineModuleModel.REDSTONE));
            if(path.equals("impeller_shaft") || path.equals("impeller_blade"))
                return new dev.oriontech.neoforge.pressure.ImpellerRenderer.Model(model);
            return isCamoHatchModel(path)?new BronzeHatchModel(model):model;
        });
    }

    private static boolean isCamoHatchModel(String path){return switch(path){
        case "bronze_fluid_input_hatch","bronze_fluid_output_hatch","me_item_input_hatch","me_fluid_input_hatch",
                "me_item_output_hatch","me_fluid_output_hatch","me_pattern_buffer"->true;
        default->false;
    };}

    @SubscribeEvent
    public static void registerMenuScreens(RegisterMenuScreensEvent event) {
        event.register(Heat.MENU.get(),dev.oriontech.neoforge.heat.HeatScreen::new);
        event.register(dev.oriontech.neoforge.registry.ModDataBank.MENU.get(), dev.oriontech.neoforge.databank.DataBankScreen::new);
        event.register(dev.oriontech.neoforge.creative.CreativeRegulator.MENU.get(), dev.oriontech.neoforge.creative.RegulatorScreen::new);
        event.register(Pressure.MENU.get(),dev.oriontech.neoforge.pressure.PressureScreen::new);
        event.register(Substation.CONTROLLER_MENU.get(), SubstationScreen::new);
        event.register(ModMenus.PUMP.get(),PumpScreen::new);
        event.register(ModMenus.ROBOT_ARM.get(),RobotArmScreen::new);
        event.register(ModMenus.ENERGY_REGULATOR.get(),EnergyRegulatorScreen::new);
        event.register(ModMenus.STEAM_FURNACE.get(), SteamFurnaceScreen::new);
        event.register(ModMenus.MACHINE_MODULE.get(), ModuleScreen::new);
        event.register(ModMenus.SINGLE_MACHINE.get(), SingleMachineScreen::new);
        event.register(ModMenus.TURBO_CHARGER.get(), TurboChargerScreen::new);
        event.register(ModMenus.ROTOR_HOLDER.get(), RotorHolderScreen::new);
        event.register(ModMenus.BATTERY_BUFFER.get(), BatteryBufferScreen::new);
        event.register(dev.oriontech.neoforge.drone.DroneMenu.TYPE.get(), dev.oriontech.neoforge.drone.DroneScreen::new);
        event.register(dev.oriontech.neoforge.grid.OvercurrentFuse.MENU.get(), OvercurrentFuseScreen::new);
        event.register(ModMenus.FLUID_TANK.get(), FluidTankScreen::new);
        event.register(ModMenus.SUPER_TANK.get(), SuperTankScreen::new);
        event.register(dev.oriontech.neoforge.me.MeHatches.MENU.get(),MeDeviceScreen::new);
        event.register(ModMenus.SUPER_CHEST.get(), SuperChestScreen::new);
        event.register(ModMenus.REDSTONE_CONTROL.get(), ControlScreen::new);
        event.register(ModMenus.TIMER.get(), TimerScreen::new);
        event.register(ModMenus.TRASH_CAN.get(), TrashScreen::new);
        event.register(ModMenus.VOID_STORAGE.get(), VoidStorageScreen::new);
        event.register(ModMenus.CAUSAL_ISOLATOR.get(), CausalIsolatorScreen::new);
        event.register(ModMenus.VOID_FLUID_STORAGE.get(), VoidFluidStorageScreen::new);
        event.register(ModMenus.BOILER.get(), BoilerScreen::new);
        event.register(ModMenus.GENERATOR.get(), GeneratorScreen::new);event.register(ModMenus.TRANSFORMER.get(),TransformerScreen::new);
        event.register(ModMenus.COKE_OVEN.get(), CokeOvenScreen::new);
        event.register(ModMenus.EBF.get(), EbfScreen::new); event.register(ModMenus.TOWER.get(), TowerScreen::new);
        event.register(ModMenus.LARGE_FURNACE.get(), dev.oriontech.neoforge.client.LargeFurnaceScreen::new);
        event.register(ModMenus.FLUID_DRILL.get(), dev.oriontech.neoforge.client.FluidDrillScreen::new);
        event.register(ModMenus.RECIPE_MULTIBLOCK.get(), RecipeMultiblockScreen::new);
        event.register(ModMenus.MINERAL_DRILL.get(), dev.oriontech.neoforge.client.MineralDrillScreen::new);
        event.register(ModMenus.HEAT_MONITOR.get(), dev.oriontech.neoforge.heat.HeatMonitorScreen::new);
        event.register(ModMenus.VEIN_FINDER.get(), dev.oriontech.neoforge.client.VeinFinderScreen::new);
        event.register(ModMenus.LONG_DISTANCE_TERMINAL.get(), dev.oriontech.neoforge.client.LongDistanceTerminalScreen::new);
    }

    @SubscribeEvent
    public static void registerDroneLayer(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(dev.oriontech.neoforge.drone.DroneModel.LAYER,
                dev.oriontech.neoforge.drone.DroneModel::createBodyLayer);
    }

    @SubscribeEvent
    public static void registerTankRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(dev.oriontech.neoforge.registry.ModBlocks.BLACK_HOLE_ENTITY.get(), BlackHoleRenderer::new);
        event.registerBlockEntityRenderer(ModRotors.ENTITY.get(), RotorRenderer::new);
        event.registerBlockEntityRenderer(dev.oriontech.neoforge.registry.ModAirCompressor.ENTITY.get(), dev.oriontech.neoforge.pressure.ImpellerRenderer::new);
        event.registerBlockEntityRenderer(dev.oriontech.neoforge.registry.ModDronePort.ENTITY.get(), dev.oriontech.neoforge.drone.DroneRenderer::new);
        event.registerBlockEntityRenderer(dev.oriontech.neoforge.registry.ModCnc.ENTITY.get(), CncRenderer::new);
        event.registerBlockEntityRenderer(dev.oriontech.neoforge.registry.ModTanks.TANK_ENTITY.get(), FluidTankRenderer::new);
        event.registerBlockEntityRenderer(dev.oriontech.neoforge.registry.ModSuperStorage.TANK_ENTITY.get(), SuperTankRenderer::new);
        event.registerBlockEntityRenderer(dev.oriontech.neoforge.registry.ModSuperStorage.CHEST_ENTITY.get(), SuperChestRenderer::new);
        event.registerBlockEntityRenderer(dev.oriontech.neoforge.registry.ModNoiseMaterials.ENTITY.get(), dev.oriontech.neoforge.client.noise.NoiseBlockRenderer::new);
        event.registerBlockEntityRenderer(dev.oriontech.neoforge.registry.ModPrecisionLaserEngraver.ENTITY.get(), PrecisionLaserEngraverRenderer::new);
    }
    @SubscribeEvent
    public static void registerVoidShader(net.neoforged.neoforge.client.event.RegisterShadersEvent event) throws java.io.IOException {
        VoidBubbleDistortion.shaders(event);
        dev.oriontech.neoforge.client.wormhole.WormholeClient.shaders(event);
        dev.oriontech.neoforge.client.noise.ScreenNoise.shaders(event);
        BlackHoleRenderer.registerShader(event);
        CncRenderer.registerShader(event);
    }
    @SubscribeEvent
    public static void registerVoidDecoration(net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent event) {
        event.register(dev.oriontech.neoforge.registry.ModBubbles.BUBBLE_ITEM.get(),(graphics,font,stack,x,y)->{
            VoidBubbleDistortion.guiItem(graphics,x,y);return false;
        });
        event.register(dev.oriontech.neoforge.registry.ModWormholes.ITEM.get(),(graphics,font,stack,x,y)->{
            VoidBubbleDistortion.guiWormholeItem(graphics,x,y);return false;
        });
    }

    @SubscribeEvent
    public static void registerStoredLiquid(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event){
        var moltenMetalTexture=net.minecraft.resources.ResourceLocation.parse("orionstech:block/fluid/molten_metal");
        for(var p:dev.oriontech.neoforge.registry.ModPetroleum.PRODUCTS){
            var texture=p.id().equals("polyethylene")?moltenMetalTexture:dev.oriontech.neoforge.registry.ModFluids.STORED_FLUID_TEXTURE;
            event.registerFluidType(new net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions(){
                @Override public net.minecraft.resources.ResourceLocation getStillTexture(){return texture;}
                @Override public net.minecraft.resources.ResourceLocation getFlowingTexture(){return getStillTexture();}
                @Override public int getTintColor(){return p.color();}
            },p.type().get());
        }
for(var metal:dev.oriontech.neoforge.registry.ModMoltenMetals.METALS)event.registerFluidType(new net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions(){
            @Override public net.minecraft.resources.ResourceLocation getStillTexture(){return net.minecraft.resources.ResourceLocation.parse("orionstech:block/fluid/"+(metal.id().equals("magmatter")||metal.id().equals("computronium")||metal.id().equals("graphene")?"molten_"+metal.id():"molten_metal"));}
            @Override public net.minecraft.resources.ResourceLocation getFlowingTexture(){return getStillTexture();}
            @Override public int getTintColor(){return metal.id().equals("computronium")||metal.id().equals("graphene")?0xFFFFFFFF:metal.tint();}
        },metal.type().get());
        event.registerFluidType(new net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions(){
            @Override public net.minecraft.resources.ResourceLocation getStillTexture(){return moltenMetalTexture;}
            @Override public net.minecraft.resources.ResourceLocation getFlowingTexture(){return getStillTexture();}
            @Override public int getTintColor(){return dev.oriontech.neoforge.material.MetalTints.STEEL;}
        },dev.oriontech.neoforge.registry.ModFluids.LIQUID_RUBBER_TYPE.get());
        event.registerFluidType(new net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions(){
            @Override public net.minecraft.resources.ResourceLocation getStillTexture(){return dev.oriontech.neoforge.registry.ModFluids.STORED_FLUID_TEXTURE;}
            @Override public net.minecraft.resources.ResourceLocation getFlowingTexture(){return getStillTexture();}
            @Override public int getTintColor(){return 0xFF4A2818;}
        },dev.oriontech.neoforge.registry.ModFluids.CREOSOTE_TYPE.get());
        event.registerFluidType(new net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions(){
            @Override public net.minecraft.resources.ResourceLocation getStillTexture(){return moltenMetalTexture;}
            @Override public net.minecraft.resources.ResourceLocation getFlowingTexture(){return getStillTexture();}
            @Override public int getTintColor(){return 0xFFDDF7F7;}
        },dev.oriontech.neoforge.registry.ModFluids.LIQUID_GLASS_TYPE.get());
        event.registerFluidType(new net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions(){
            @Override public net.minecraft.resources.ResourceLocation getStillTexture(){return dev.oriontech.neoforge.registry.ModFluids.STORED_FLUID_TEXTURE;}
            @Override public net.minecraft.resources.ResourceLocation getFlowingTexture(){return getStillTexture();}
            @Override public int getTintColor(){return 0xFFD8EEFF;}
        },dev.oriontech.neoforge.registry.ModFluids.LIQUID_AIR_TYPE.get());
    }
    private static int heatPipeTint(int index) {
        return index==1 ? GOLD_TINT : dev.oriontech.neoforge.material.MetalTints.ALUMINUM;
    }
    private static ItemColor solidTint(int color) {
        return (stack, tintIndex) -> color;
    }
    @SubscribeEvent
    public static void wrapRotatingItems(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult event) {
        dev.oriontech.neoforge.client.item.RotatingItemModels.bake(event);
        dev.oriontech.neoforge.client.noise.NoiseItemModels.bake(event);
    }

    private static int motorLayerTint(net.minecraft.world.item.ItemStack stack, int tintIndex) {
        return switch (tintIndex) {
            case 0 -> STEEL_TINT;
            case 1 -> IRON_TINT;
            case 2 -> COPPER_TINT;
            default -> WHITE;
        };
    }

    private static int itemPipeTint(int color,int index){return index==1?0xFFFF6666:index==2?0xFF66FF66:color;}
    @SubscribeEvent public static void itemPipeColors(RegisterColorHandlersEvent.Item event){event.register((stack,index)->index==0?0xFF454545:WHITE,dev.oriontech.neoforge.registry.ModOreProcessing.RAW_COAL.get());event.register((stack,index)->index==0?dev.oriontech.neoforge.registry.ModSulfurOre.TINT:WHITE,dev.oriontech.neoforge.registry.ModOreProcessing.RAW_SULFUR.get());event.register((stack,index)->index==0?dev.oriontech.neoforge.registry.ModSulfurOre.TINT:WHITE,dev.oriontech.neoforge.registry.ModSulfurOre.STONE_ITEM.get(),dev.oriontech.neoforge.registry.ModSulfurOre.DEEPSLATE_ITEM.get());event.register((stack,index)->index==0?dev.oriontech.neoforge.material.MetalTints.BRONZE:WHITE,dev.oriontech.neoforge.pump.Pump.ITEM.get());for(var pipe:dev.oriontech.neoforge.registry.ModItemPipes.PIPES)event.register((stack,index)->itemPipeTint(pipe.material().color(),index),pipe.item().get());}
    @SubscribeEvent public static void pipePortModels(net.neoforged.neoforge.client.event.ModelEvent.RegisterGeometryLoaders event) {
        PipePortGeometry.register(event);
    }
    @SubscribeEvent public static void itemPipeRenderer(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event){
        event.registerBlockEntityRenderer(dev.oriontech.neoforge.registry.ModItemPipes.ENTITY.get(),ItemPipeArmRenderer::new);
        event.registerBlockEntityRenderer(ModPipes.PIPE_ENTITY.get(),ItemPipeArmRenderer::new);
    }
}



