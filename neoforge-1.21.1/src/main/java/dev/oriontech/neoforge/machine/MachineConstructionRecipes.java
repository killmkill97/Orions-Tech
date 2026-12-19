package dev.oriontech.neoforge.machine;

import dev.gridengineering.block.WireGauge;
import dev.oriontech.neoforge.hatch.HatchConversions;
import dev.oriontech.neoforge.registry.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.*;
import static dev.oriontech.neoforge.machine.ProcessingRecipe.ItemInput.*;

/** OT 내장 조합기/백동 와이어밀 명세. 레시피와 EMI가 같은 수치를 읽는다. */
public final class MachineConstructionRecipes {
    public static List<ProcessingRecipe> assembler(){
        var tin=ModMoltenMetals.METALS.stream().filter(m->m.id().equals("tin")).findFirst().orElseThrow().fluid().get();
        var moltenCupronickel=ModMoltenMetals.METALS.stream().filter(m->m.id().equals("cupronickel")).findFirst().orElseThrow().fluid().get();
        var coatedTin=item("gridengineering:copper_wire_4mm");
        var recipes=new ArrayList<>(List.of(
            new ProcessingRecipe("large_furnace_controller",List.of(exact(ModItems.LV_HULL.get(),1),exact(ModItems.HEATPROOF_CASING.get(),4),exact(item("gridengineering:coated_iron_wire_8mm"),2),exact(Items.FURNACE,4),ModCircuits.ingredient(PowerTier.LV,3)),List.of(),List.of(new ItemStack(ModItems.LARGE_FURNACE_CONTROLLER.get())),List.of(),32,400),
            new ProcessingRecipe("electric_blast_furnace_controller",List.of(exact(ModItems.LV_ALLOY_SMELTER.get(),1),exact(ModItems.HEATPROOF_CASING.get(),4),exact(coatedTin,2),dev.oriontech.neoforge.registry.ModCircuits.ingredient(PowerTier.LV,4),exact(Items.FURNACE,4)),List.of(),List.of(new ItemStack(ModItems.ELECTRIC_BLAST_FURNACE_CONTROLLER.get())),List.of(),32,400),
            new ProcessingRecipe("cupronickel_coil",List.of(exact(ModWires.bare(WireGauge.MM_2).item().get(),8),exact(ModItems.IRON_FOIL.get(),8)),List.of(new FluidStack(tin,144)),List.of(new ItemStack(ModItems.CUPRONICKEL_COIL.get(),2)),List.of(),32,100),
            new ProcessingRecipe("kanthal_coil",List.of(exact(ModAdvancedWires.WIRES.stream().filter(w->w.material().id().equals("kanthal")&&w.gauge()==WireGauge.MM_2&&w.coating()==dev.gridengineering.block.WireCoating.BARE).findFirst().orElseThrow().item().get(),8),exact(ModItems.ALUMINUM_FOIL.get(),8)),List.of(new FluidStack(moltenCupronickel,144)),List.of(new ItemStack(ModItems.KANTHAL_COIL.get(),2)),List.of(),128,100),
            hatch("item_input_bus_lv",Items.CHEST),hatch("fluid_input_hatch_lv",Items.GLASS),hatch("energy_input_hatch_lv",coatedTin),
            mvHatch("item_input_bus_mv",Items.CHEST),mvHatch("fluid_input_hatch_mv",Items.GLASS),mvHatch("energy_input_hatch_mv",item("orionstech:cupronickel_wire_4mm"))));
        for(var frame:ModFrames.FRAMES)recipes.add(new ProcessingRecipe(frame.metal()+"_frame",List.of(exact(item("orionstech:"+frame.frameIngredient()),4)),List.of(),List.of(new ItemStack(frame.item().get())),List.of(),8,40));
        for(var metal:List.of("steel","aluminum"))recipes.add(new ProcessingRecipe(metal+"_solid_casing",List.of(exact(item("orionstech:"+metal+"_frame"),1),exact(item("orionstech:"+metal+"_plate"),6)),List.of(),List.of(new ItemStack(item("orionstech:"+metal+"_solid_casing"),2)),List.of(),8,40));
        recipes.add(new ProcessingRecipe("long_distance_item_terminal",List.of(ModCircuits.ingredient(PowerTier.MV,2),exact(item("orionstech:steel_medium_fluid_pipe"),4),exact(Items.CHEST,8)),List.of(),List.of(new ItemStack(ModLongDistance.ITEM_TERMINAL_ITEM.get(),2)),List.of(),128,200));
        recipes.add(new ProcessingRecipe("long_distance_fluid_terminal",List.of(ModCircuits.ingredient(PowerTier.MV,2),exact(item("orionstech:aluminum_medium_fluid_pipe"),4),exact(ModTanks.TANK_ITEM.get(),2)),List.of(),List.of(new ItemStack(ModLongDistance.FLUID_TERMINAL_ITEM.get(),2)),List.of(),128,200));
        var mvArm=ModMvMachines.PARTS.stream().filter(part->part.kind()==ModMvMachines.PartKind.ROBOT_ARM).findFirst().orElseThrow().item().get();
        recipes.add(new ProcessingRecipe("long_distance_item_pipe",List.of(exact(item("orionstech:steel_large_fluid_pipe"),2),exact(Items.HOPPER,4),exact(mvArm,1)),List.of(),List.of(new ItemStack(ModLongDistance.ITEM_PIPE_ITEM.get(),64)),List.of(),128,400));
        recipes.add(new ProcessingRecipe("long_distance_fluid_pipe",List.of(exact(item("orionstech:aluminum_large_fluid_pipe"),2),exact(ModItems.ALUMINUM_ROTOR.get(),2),exact(ModMvMachines.PARTS.stream().filter(part->part.kind()==ModMvMachines.PartKind.MOTOR).findFirst().orElseThrow().item().get(),2)),List.of(),List.of(new ItemStack(ModLongDistance.FLUID_PIPE_ITEM.get(),64)),List.of(),128,400));
        recipes.add(new ProcessingRecipe("corrosion_resistant_aluminum_casing",List.of(exact(item("orionstech:aluminum_solid_casing"),2),exact(ModItems.GLASS_PLATE.get(),1),exact(item("orionstech:steel_frame"),1)),List.of(),List.of(new ItemStack(item("orionstech:corrosion_resistant_aluminum_casing"),2)),List.of(),48,100));
        recipes.add(new ProcessingRecipe("fluid_drill_controller",List.of(exact(ModMvMachines.HULL_ITEM.get(),1),exact(item("orionstech:aluminum_solid_casing"),4),exact(ModMvMachines.PARTS.stream().filter(part->part.kind()==ModMvMachines.PartKind.EMITTER).findFirst().orElseThrow().item().get(),1),exact(ModItems.ALUMINUM_PLATE.get(),8),exact(ModMvMachines.PARTS.stream().filter(part->part.kind()==ModMvMachines.PartKind.MOTOR).findFirst().orElseThrow().item().get(),4),exact(ModItems.ALUMINUM_ROTOR.get(),2),ModCircuits.ingredient(PowerTier.MV,4)),List.of(),List.of(new ItemStack(ModFluidDrill.ITEM.get())),List.of(),128,600));
        return List.copyOf(recipes);
    }
    private static ProcessingRecipe hatch(String output,Item component){return new ProcessingRecipe(output,List.of(exact(ModItems.LV_CASING.get(),1),exact(component,1)),List.of(),List.of(new ItemStack(HatchConversions.item(output))),List.of(),8,20);}
    private static ProcessingRecipe mvHatch(String output,Item component){return new ProcessingRecipe(output,List.of(exact(ModMvMachines.CASING_ITEM.get(),1),exact(component,1)),List.of(),List.of(new ItemStack(HatchConversions.item(output))),List.of(),8,20);}
    public static List<ProcessingRecipe> wires(){
        var wire=ModWires.bare(WireGauge.MM_1);
        return List.of(new ProcessingRecipe(wire.item().getId().getPath(),List.of(exact(ModItems.CUPRONICKEL_INGOT.get(),1)),List.of(),List.of(new ItemStack(wire.item().get(),2)),List.of(),8,100));
    }
    private static Item item(String id){var key=ResourceLocation.parse(id);if(!BuiltInRegistries.ITEM.containsKey(key))throw new IllegalStateException("Missing construction ingredient: "+id);return BuiltInRegistries.ITEM.get(key);}
    private MachineConstructionRecipes(){}
}



