package dev.oriontech.neoforge.clipboard;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.battery.BatteryBufferBlockEntity;
import dev.kmutliblock.block.entity.FluidHatchBlockEntity;
import dev.kmutliblock.block.entity.ItemBusBlockEntity;
import dev.kmutliblock.multiblock.PartRole;
import dev.oriontech.neoforge.battery.TurboChargerBlockEntity;
import dev.oriontech.neoforge.boiler.BoilerBlockEntity;
import dev.oriontech.neoforge.diode.DiodeBlock;
import dev.oriontech.neoforge.diode.DiodeBlockEntity;
import dev.oriontech.neoforge.distillation.TowerRuntime;
import dev.oriontech.neoforge.drill.FluidDrillRuntime;
import dev.oriontech.neoforge.drill.MineralDrillRuntime;
import dev.oriontech.neoforge.ebf.EbfGasRecipes;
import dev.oriontech.neoforge.ebf.EbfRuntime;
import dev.oriontech.neoforge.filter.ClipboardFilters;
import dev.oriontech.neoforge.generator.GeneratorBlock;
import dev.oriontech.neoforge.generator.GeneratorBlockEntity;
import dev.oriontech.neoforge.largefurnace.LargeFurnaceRuntime;
import dev.oriontech.neoforge.machine.SingleMachineBlockEntity;
import dev.oriontech.neoforge.multiblock.RecipeMultiblockOverclockRuntime;
import dev.oriontech.neoforge.multiblock.MetalForming;
import dev.oriontech.neoforge.registry.ModMetalForming;
import dev.oriontech.neoforge.pump.Pump;
import dev.oriontech.neoforge.superstorage.SuperChestBlockEntity;
import dev.oriontech.neoforge.superstorage.SuperTankBlockEntity;
import dev.oriontech.neoforge.tank.FluidTankBlockEntity;
import dev.oriontech.neoforge.tool.MachineWorkControl;
import dev.oriontech.neoforge.transformer.TransformerBlockEntity;
import dev.oriontech.neoforge.trash.TrashCan;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;

/** A whitelist of user controls. Never serialize a block entity or replace its persistent data. */
final class MachineSettings {
    private MachineSettings() {}

    static String kind(BlockEntity be) {
        if (be == null || be.isRemoved()) return null;
        if (be instanceof SingleMachineBlockEntity machine) return "machine/" + machine.kind().id();
        if (be instanceof GeneratorBlockEntity) return "generator/" + ((GeneratorBlock)be.getBlockState().getBlock()).kind();
        if (be instanceof BoilerBlockEntity) return "boiler";
        if (be instanceof ApiMachineControllerBlockEntity c && (MachineWorkControl.supports(c)
                || RecipeMultiblockOverclockRuntime.owns(c))) return "controller/" + c.targetDefinitionId();
        if (be instanceof TransformerBlockEntity) return "transformer";
        if (be instanceof DiodeBlockEntity) return "diode";
        if (be instanceof BatteryBufferBlockEntity) return "battery_buffer";
        if (be instanceof TurboChargerBlockEntity) return "charger";
        if (be instanceof ItemBusBlockEntity bus) return "bus/" + bus.role();
        if (be instanceof FluidHatchBlockEntity hatch) return "hatch/" + hatch.role();
        if (be instanceof Pump.Entity) return "pump";
        if (be instanceof FluidTankBlockEntity tank && !tank.creative()) return "tank";
        if (be instanceof SuperTankBlockEntity) return "super_tank";
        if (be instanceof SuperChestBlockEntity) return "super_chest";
        if (be instanceof TrashCan.Entity) return "trash";
        return null;
    }

    static CompoundTag copy(BlockEntity be, String kind) {
        var data = new CompoundTag();
        data.putString("kind", kind);
        data.putString("source", BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).toString());
        ClipboardFilters.copy(be, data);
        if (MachineWorkControl.supports(be)) data.putBoolean("paused", MachineWorkControl.paused(be));
        if (be instanceof SingleMachineBlockEntity machine) data.putInt("tier", machine.selectedTier());
        else if (be instanceof GeneratorBlockEntity generator) data.putString("output", generator.output().getName());
        else if (be instanceof TransformerBlockEntity transformer) {
            data.putString("output", transformer.output().getName());
            data.putBoolean("stepUp", transformer.stepUp());
        } else if (be instanceof DiodeBlockEntity) data.putInt("current", be.getBlockState().getValue(DiodeBlock.CURRENT_STEP));
        else if (be instanceof BatteryBufferBlockEntity buffer) data.putInt("current", buffer.currentStep());
        else if (be instanceof FluidHatchBlockEntity hatch && hatch.role() == PartRole.FLUID_OUTPUT)
            data.putString("outputFilter", BuiltInRegistries.FLUID.getKey(hatch.outputFilter()).toString());
        else if (be instanceof SuperTankBlockEntity tank) data.putBoolean("void", tank.voidMode());
        else if (be instanceof SuperChestBlockEntity chest) data.putBoolean("void", chest.voidMode());
        else if (be instanceof TrashCan.Entity trash) data.put("trash", trash.filters.save(be.getLevel().registryAccess()));
        else if (be instanceof ApiMachineControllerBlockEntity c) copyController(c, data);
        return data;
    }

    static int paste(BlockEntity be, CompoundTag data) {
        int skipped = ClipboardFilters.paste(be, data);
        if (MachineWorkControl.supports(be) && data.contains("paused"))
            MachineWorkControl.setPaused(be, data.getBoolean("paused"));
        var output = Direction.byName(data.getString("output"));
        if (be instanceof SingleMachineBlockEntity machine && data.contains("tier")) {
            int tier = Math.clamp(data.getInt("tier"), 0, machine.physicalTier().ordinal());
            machine.selectTier(tier - machine.selectedTier());
        } else if (be instanceof GeneratorBlockEntity generator && output != null) generator.setOutput(output);
        else if (be instanceof TransformerBlockEntity transformer && output != null) {
            if (!transformer.setOutput(output)) skipped++;
            else if (transformer.stepUp() != data.getBoolean("stepUp")) transformer.toggleMode();
        } else if (be instanceof DiodeBlockEntity diode && data.contains("current")) diode.setCurrentStep(data.getInt("current"));
        else if (be instanceof BatteryBufferBlockEntity buffer) buffer.setCurrentStep(data.contains("current")
                ? data.getInt("current") : Math.min(data.getInt("inputStep"), data.getInt("outputStep")));
        else if (be instanceof FluidHatchBlockEntity hatch && data.contains("outputFilter")) {
            var id = ResourceLocation.tryParse(data.getString("outputFilter"));
            var filter = id == null ? null : BuiltInRegistries.FLUID.getOptional(id).orElse(null);
            var contents = hatch.storedFluid();
            if (filter == null || (filter != Fluids.EMPTY && !contents.isEmpty() && !contents.is(filter))
                    || !hatch.setOutputFilter(filter)) skipped++;
        } else if (be instanceof SuperTankBlockEntity tank && data.contains("void")) tank.setVoidMode(data.getBoolean("void"));
        else if (be instanceof SuperChestBlockEntity chest && data.contains("void")) chest.setVoidMode(data.getBoolean("void"));
        else if (be instanceof TrashCan.Entity trash && data.contains("trash")) {
            trash.filters.load(data.getCompound("trash"), be.getLevel().registryAccess());
            trash.changed();
        } else if (be instanceof ApiMachineControllerBlockEntity c) skipped += pasteController(c, data);
        return skipped;
    }

    private static void copyController(ApiMachineControllerBlockEntity c, CompoundTag data) {
        if (EbfRuntime.owns(c)) {
            data.putBoolean("gas", EbfGasRecipes.enabled(c));
            if (c.isFormed()) data.putInt("tier", EbfRuntime.selected(c));
        } else if (TowerRuntime.owns(c)) {
            data.putBoolean("fractionation", TowerRuntime.fractionation(c));
            if (c.isFormed()) data.putInt("tier", TowerRuntime.selected(c));
        } else if (LargeFurnaceRuntime.owns(c)) data.putBoolean("alloy", LargeFurnaceRuntime.alloyMode(c));
        else if (c.isFormed()) {
            if (FluidDrillRuntime.owns(c)) data.putInt("tier", FluidDrillRuntime.selected(c));
            else if (MineralDrillRuntime.owns(c)) data.putInt("tier", MineralDrillRuntime.selected(c));
            else if (RecipeMultiblockOverclockRuntime.owns(c)) data.putInt("tier", RecipeMultiblockOverclockRuntime.selected(c));
            if (ModMetalForming.ID.equals(c.targetDefinitionId())) data.putInt(MetalForming.MODE, MetalForming.mode(c));
        }
    }

    private static int pasteController(ApiMachineControllerBlockEntity c, CompoundTag data) {
        int skipped = 0;
        if (EbfRuntime.owns(c) && data.contains("gas") && data.getBoolean("gas") != EbfGasRecipes.enabled(c)
                && !EbfGasRecipes.toggle(c)) skipped++;
        if (TowerRuntime.owns(c) && data.contains("fractionation") && data.getBoolean("fractionation") != TowerRuntime.fractionation(c)
                && !TowerRuntime.toggleFractionation(c)) skipped++;
        if (LargeFurnaceRuntime.owns(c) && data.contains("alloy") && data.getBoolean("alloy") != LargeFurnaceRuntime.alloyMode(c)
                && !LargeFurnaceRuntime.toggleMode(c)) skipped++;
        if (ModMetalForming.ID.equals(c.targetDefinitionId()) && data.contains(MetalForming.MODE)) {
            int mode = data.getInt(MetalForming.MODE);
            if (mode < 0 || mode >= MetalForming.MODES.size() || !c.isFormed() || !c.setVariable(MetalForming.MODE, mode)) skipped++;
        }
        if (!data.contains("tier") || data.getInt("tier") < 0) return skipped;
        if (!c.isFormed()) return skipped + 1;
        int tier = data.getInt("tier");
        boolean success = false;
        if (EbfRuntime.owns(c)) success = c.setVariable("ebf_selected_tier", Math.min(tier, EbfRuntime.maximum(c)));
        else if (TowerRuntime.owns(c)) success = c.setVariable("tower_tier", Math.min(tier, TowerRuntime.maximum(c)));
        else if (FluidDrillRuntime.owns(c)) success = FluidDrillRuntime.select(c, Math.min(tier, FluidDrillRuntime.maximum(c)));
        else if (MineralDrillRuntime.owns(c)) success = MineralDrillRuntime.select(c, Math.min(tier, MineralDrillRuntime.maximum(c)));
        else if (RecipeMultiblockOverclockRuntime.owns(c))
            success = RecipeMultiblockOverclockRuntime.select(c, Math.min(tier, RecipeMultiblockOverclockRuntime.maximum(c)));
        return success ? skipped : skipped + 1;
    }
}
