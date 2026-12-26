package dev.oriontech.neoforge.registry;

import dev.oriontech.common.OrionTech;
import dev.kmutliblock.registry.ApiContent;
import dev.spacedcore.registry.NFContent;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/** Orion's Tech 전용 크리에이티브 탭. */
public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, OrionTech.MOD_ID);

    public static final Supplier<CreativeModeTab> ORIONSTECH = CREATIVE_MODE_TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup." + OrionTech.MOD_ID + ".main"))
            .icon(() -> new ItemStack(ModItems.TIN_INGOT.get()))
            .displayItems((parameters, output) -> {
                for(var entry:dev.oriontech.neoforge.me.MeHatches.ENTRIES)output.accept(entry.item().get());
                output.accept(dev.oriontech.neoforge.me.MeHatches.ACTIVE_MODULE_ITEM.get());
                output.accept(dev.oriontech.neoforge.voidstorage.VoidStorage.ITEM.get());
                output.accept(dev.oriontech.neoforge.isolator.CausalIsolator.ITEM.get());
                output.accept(ModS7Core.ITEM.get());
                output.accept(dev.oriontech.neoforge.voidfluidstorage.VoidFluidStorage.ITEM.get());
                for(var material:ModMachineTools.MATERIALS){
                    output.accept(material.wrench().get());
                    output.accept(material.hammer().get());
                    output.accept(material.wireCutter().get());
                }
                for (var item : ModItems.MATERIALS) {
                    output.accept(item.get());
                }
                output.accept(ModItems.ENERGY_BATTERY.get());
                output.accept(ModItems.LARGE_ENERGY_BATTERY.get());
                output.accept(ModItems.ENERGY_ORB.get());
                for(var circuit:ModCircuits.CIRCUITS)output.accept(circuit.item().get());
                output.accept(ModMolds.EMPTY_MOLD.get());
                for(var form:ModMolds.FORMS)output.accept(form.mold().get());
                for(var mold:ModMolds.PIPE_MOLDS)output.accept(mold.get());
                for(var metal:ModMoltenMetals.METALS)output.accept(metal.bucket().get());
                output.accept(ModPipes.VALVE_ITEM.get());
                output.accept(ModPipes.ITEM_VALVE_ITEM.get());
                output.accept(ModPipes.ENERGY_REGULATOR_ITEM.get());
                for (var pump : ModPipes.PUMPS) output.accept(pump.get());
                for (var item : ModPipes.ITEMS) output.accept(item.get());
                output.accept(dev.oriontech.neoforge.pump.Pump.ITEM.get());
                output.accept(dev.oriontech.neoforge.pump.Pump.STEEL_ITEM.get());
                output.accept(ModSulfurOre.STONE_ITEM.get());output.accept(ModSulfurOre.DEEPSLATE_ITEM.get());
                for (var pipe : ModItemPipes.PIPES) output.accept(pipe.item().get());
                for (var item : ModTanks.ITEMS) output.accept(item.get());
                for (var tank : ModSuperStorage.TANKS) output.accept(tank.item().get());
                for (var chest : ModSuperStorage.CHESTS) output.accept(chest.item().get());
                output.accept(ModWormholes.ITEM.get());
                for (var item : ModBubbles.ITEMS) output.accept(item.get());
                output.accept(ModBoilers.ITEM.get());
                output.accept(ModBoilers.STEEL_ITEM.get());
                for(var transformer:ModTransformers.TRANSFORMERS)output.accept(transformer.item().get());
                output.accept(dev.oriontech.neoforge.grid.GridController.BLOCK.get());
                output.accept(dev.oriontech.neoforge.grid.OvercurrentFuse.FUSE.get());
                dev.oriontech.neoforge.grid.OvercurrentFuse.BLOCKS.values().forEach(block -> output.accept(block.get()));
                ModDiodes.BLOCKS.values().forEach(block -> output.accept(block.get()));
                ModTurboChargers.BLOCKS.values().forEach(block -> output.accept(block.get()));
                ModBatteryBuffers.BLOCKS.values().forEach(block -> output.accept(block.get()));
                output.accept(ModGenerators.ITEM.get());
                output.accept(ModGenerators.MV_ITEM.get());output.accept(ModGenerators.MV_GAS_ITEM.get());output.accept(ModGenerators.MV_COMBUSTION_ITEM.get());
                output.accept(ModMvMachines.CASING_ITEM.get());output.accept(ModMvMachines.HULL_ITEM.get());
                for(var machine:ModMvMachines.MACHINES)output.accept(machine.item().get());
                output.accept(ModHvMachines.CASING_ITEM.get());output.accept(ModHvMachines.HULL_ITEM.get());
                for(var machine:ModHvMachines.MACHINES)output.accept(machine.item().get());
                output.accept(ModGenerators.HV_ITEM.get());output.accept(ModGenerators.HV_GAS_ITEM.get());output.accept(ModGenerators.HV_COMBUSTION_ITEM.get());
                for(var part:ModMvMachines.PARTS)output.accept(part.item().get());
                for(var part:ModHvParts.PARTS)output.accept(part.item().get());
                for(var casing:ModUpperTiers.CASINGS){output.accept(casing.item().get());output.accept(casing.hullItem().get());}
                for(var machine:ModUpperTiers.MACHINES)output.accept(machine.item().get());
                for(var part:ModUpperTiers.PARTS)output.accept(part.item().get());
                for(var wire:ModAdvancedWires.WIRES)output.accept(wire.item().get());
                output.accept(ModNeodymium.ORE_ITEM.get());output.accept(ModNeodymium.DEEPSLATE_ITEM.get());
                output.accept(ModNoiseMaterials.ITEM.get());
                for(var item:ModRubberTrees.ITEMS)output.accept(item.get());
                for(var metal:ModMetalStorage.METALS)output.accept(metal.item().get());
                for(var frame:ModFrames.FRAMES)output.accept(frame.item().get());
                output.accept(dev.oriontech.neoforge.heat.Heat.PIPE.get());
                output.accept(dev.oriontech.neoforge.optical.OpticalDataCable.BLOCK.get());
                output.accept(dev.oriontech.neoforge.creative.CreativeRegulator.COMPRESSOR.get());
                output.accept(dev.oriontech.neoforge.creative.CreativeRegulator.THERMOSTAT.get());
                output.accept(dev.oriontech.neoforge.heat.Heat.HATCH.get());
                dev.oriontech.neoforge.heat.Heat.FANS.values().forEach(block -> output.accept(block.get()));
                output.accept(dev.oriontech.neoforge.pressure.Pressure.PIPE_ITEM.get());
                for(var port:dev.oriontech.neoforge.pressure.Pressure.PORTS)output.accept(port.item().get());
                output.accept(ModAirCompressor.ITEM.get());
                output.accept(ModDataBank.ITEM.get());
                output.accept(ModDataBank.INPUT.get());
                output.accept(ModDataBank.OUTPUT.get());
                output.accept(ModLargeGasTurbine.ITEM.get());
                output.accept(ModLargeCombustionTurbine.ITEM.get());
                ModRotors.HOLDERS.values().forEach(holder -> output.accept(holder.get()));
                ModRotors.ROTORS.values().forEach(rotor -> output.accept(rotor.get()));
                output.accept(ModDronePort.ITEM.get());
                output.accept(ModDronePort.HATCH_ITEM.get());
                output.accept(ModLargeElectrolyzer.ITEM.get());
                output.accept(ModFluidDrill.ITEM.get());output.accept(ModTower.ITEM.get());output.accept(ModPrecisionLaserEngraver.ITEM.get());output.accept(ModVacuumCooler.ITEM.get());output.accept(ModS7Entities.ITEM.get());output.accept(ModCnc.ITEM.get());output.accept(ModLargeChemicalReactor.ITEM.get());output.accept(ModMetalForming.ITEM.get()); for(var fluid:ModPetroleum.PRODUCTS)output.accept(fluid.bucket().get());
                for(var casing:ModSolidCasings.CASINGS)output.accept(casing.item().get());
                output.accept(ModLaserPrecisionBlocks.LASER_SAFETY_GLASS_ITEM.get());
                output.accept(ModLaserPrecisionBlocks.PRECISION_LASER_EMITTER_ITEM.get());
                output.accept(ModLaserPrecisionBlocks.PRECISION_PEDESTAL_ITEM.get());
                for(var drill:ModMineralDrills.DRILLS)output.accept(drill.item().get());
                for(var wire:ModWires.WIRES)output.accept(wire.item().get());
                for(var wire:ModWires.SILVER_WIRES)output.accept(wire.item().get());
                for(var hatch:ModBronzeHatches.HATCHES)output.accept(hatch.item().get());
                output.accept(ModOreProcessing.RAW_COAL.get());output.accept(ModOreProcessing.RAW_SULFUR.get());
                output.accept(ModOreProcessing.RAW_REDSTONE.get());
                for(var ore:ModPlanetOres.ORES)output.accept(ore.item().get());
                output.accept(ModOreProcessing.RAW_ILMENITE.get());
                output.accept(ModOreProcessing.RAW_CHROMIUM.get());
                output.accept(ModOreProcessing.RAW_MANGANESE.get());
                output.accept(ModOreProcessing.RAW_MAGNESIUM.get());
                output.accept(ModOreProcessing.RAW_PLATINUM.get());
                output.accept(ModOreProcessing.RAW_ZIRCONIUM.get());
                for(var ore:ModOres.ORES){
                    output.accept(ore.stoneItem().get());output.accept(ore.deepslateItem().get());output.accept(ore.raw().get());
                }
                for(var form:ModOreProcessing.FORMS)output.accept(form.item().get());
                ApiContent.addCreativeItems(output);
                NFContent.addCreativeItems(output);
            })
            .build());

    private ModCreativeTabs() {
    }
}
