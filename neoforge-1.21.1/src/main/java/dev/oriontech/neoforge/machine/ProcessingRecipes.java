package dev.oriontech.neoforge.machine;

import dev.oriontech.neoforge.registry.ModItems;
import dev.oriontech.neoforge.registry.ModMolds;
import dev.oriontech.neoforge.registry.ModFluids;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.*;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.*;
import static dev.oriontech.neoforge.machine.ProcessingRecipe.ItemInput.*;

/** 등록 완료 후 처음 접근할 때 만드는 공통 처리/EMI 명세. */
public final class ProcessingRecipes {
    private ProcessingRecipes(){}
    private static final class Loaded {static final Map<MachineKind,List<ProcessingRecipe>> ALL=create();}
    public static List<ProcessingRecipe> forMachine(MachineKind kind){return forMachine(kind,false);}
    public static List<ProcessingRecipe> forMachine(MachineKind kind, net.minecraft.world.item.crafting.RecipeManager manager, boolean client){
        if(kind==MachineKind.DISASSEMBLER)return DisassemblyRecipes.recipes(manager,client);
        var result=new ArrayList<ProcessingRecipe>();
        int preferredCount=0;
        if(manager!=null)for(var holder:manager.getAllRecipesFor(dev.oriontech.neoforge.registry.ModGenerators.MACHINE_TYPE.get())){
            var id=holder.id();var recipe=holder.value().convert("data/"+id.getNamespace()+"/"+id.getPath(),kind);
            if(recipe==null)continue;
            if(holder.value().preferred())result.add(preferredCount++,recipe);
            else result.add(recipe);
        }
        result.addAll(forMachine(kind,client));
        // Stable sort keeps preferred recipes first when the number of required faces is equal.
        if (kind == MachineKind.ROCK_GENERATOR)
            result.sort(Comparator.comparingInt((ProcessingRecipe r) -> r.itemsIn().size() + r.fluidIngredients().size()).reversed());
        return switch(kind){
            case CRUSHER, ORE_WASHER, ORE_CONCENTRATOR, ELECTROLYZER -> OreProcessingRecipes.withByproducts(kind,result,manager);
            default -> result;
        };
    }
    public static boolean accepts(MachineKind kind,int slot,ItemStack stack,boolean client,net.minecraft.world.item.crafting.RecipeManager manager){
        if(!matchesMoldSlot(kind,slot,stack))return false;
        return forMachine(kind,manager,client).stream().anyMatch(r->r.itemsIn().stream().anyMatch(i->r.matchesItem(i,stack)));
    }
    public static List<ProcessingRecipe> forMachine(MachineKind kind,boolean client){
        var recipes=Loaded.ALL.getOrDefault(kind,List.of());
        return kind==MachineKind.EXTRACTOR?MetalProcessingRecipes.filteredExtractor(recipes,client):recipes;
    }
    public static boolean accepts(MachineKind kind,ItemStack stack){return forMachine(kind).stream().anyMatch(r->r.itemsIn().stream().anyMatch(i->r.matchesItem(i,stack)));}
    public static boolean accepts(MachineKind kind,int slot,ItemStack stack,boolean client){
        if(!matchesMoldSlot(kind,slot,stack))return false;
        return forMachine(kind,client).stream().anyMatch(r->r.itemsIn().stream().anyMatch(i->r.matchesItem(i,stack)));
    }
    static boolean matchesMoldSlot(MachineKind kind,int slot,ItemStack stack){
        if(kind.moldSlot()<0)return true;
        if(ModMolds.isPipeMold(stack))return kind==MachineKind.EXTRUDER && slot==kind.moldSlot();
        boolean mold=ModMolds.FORMS.stream().anyMatch(form->stack.is(form.mold().get()));
        return mold==(slot==kind.moldSlot());
    }
    private static Map<MachineKind,List<ProcessingRecipe>> create(){
        Map<MachineKind,List<ProcessingRecipe>> all=new EnumMap<>(MachineKind.class);
        for(var kind:List.of(MachineKind.BENDER,MachineKind.WIREMILL))all.put(kind,MachineRecipes.forMachine(kind).stream().map(r->ProcessingRecipe.fromLegacy(BuiltInRegistries.ITEM.getKey(r.input()).getPath(),r)).toList());
        // OT 금속의 판/포일 쌍을 찾아 벤더 포일 레시피를 자동 등록한다.
        var bender=new ArrayList<>(all.get(MachineKind.BENDER));
        for(var plateId:BuiltInRegistries.ITEM.keySet().stream()
                .filter(id->id.getNamespace().equals("orionstech")&&id.getPath().endsWith("_plate"))
                .sorted().toList()){
            String metal=plateId.getPath().substring(0,plateId.getPath().length()-"_plate".length());
            if(!MetalProcessingRecipes.autoRecipes(metal))continue;
            var foilId=ResourceLocation.fromNamespaceAndPath("orionstech",metal+"_foil");
            if(!BuiltInRegistries.ITEM.containsKey(foilId))continue;
            Item plate=BuiltInRegistries.ITEM.get(plateId),foil=BuiltInRegistries.ITEM.get(foilId);
            bender.add(new ProcessingRecipe(metal+"_foil",List.of(tagged("plates/"+metal,1,plate)),List.of(),
                    List.of(new ItemStack(foil,2)),List.of(),16,40));
        }
        all.put(MachineKind.BENDER,List.copyOf(bender));
        // 막대가 등록된 OT 금속을 기준으로 생성해 후속 금속도 같은 규칙을 따른다.
        var lathe=new ArrayList<ProcessingRecipe>();
        for(var rodId:BuiltInRegistries.ITEM.keySet().stream().filter(id->id.getNamespace().equals("orionstech")&&id.getPath().endsWith("_rod")).sorted().toList()){
            String metal=rodId.getPath().substring(0,rodId.getPath().length()-4);
            if(!MetalProcessingRecipes.autoRecipes(metal))continue;
            var ingotId=ResourceLocation.fromNamespaceAndPath("orionstech",metal+"_ingot");
            if(!BuiltInRegistries.ITEM.containsKey(ingotId))ingotId=ResourceLocation.withDefaultNamespace(metal+"_ingot");
            if(!BuiltInRegistries.ITEM.containsKey(ingotId))continue;
            lathe.add(new ProcessingRecipe(metal,List.of(tagged("ingots/"+metal,1,BuiltInRegistries.ITEM.get(ingotId))),List.of(),List.of(new ItemStack(BuiltInRegistries.ITEM.get(rodId),2)),List.of(),4,100));
        }
        all.put(MachineKind.LATHE,List.copyOf(lathe));
        append(all,MachineKind.LATHE,new ProcessingRecipe("glass_lens",List.of(exact(ModItems.GLASS_PLATE.get(),1)),List.of(),List.of(new ItemStack(ModItems.GLASS_LENS.get())),List.of(),256,200));
        var crusher=new ArrayList<ProcessingRecipe>();
        addCrushing(crusher,"titanium",ModItems.TITANIUM_INGOT.get(),ModItems.TITANIUM_DUST.get());
        addCrushing(crusher,"tungsten_steel",ModItems.TUNGSTEN_STEEL_INGOT.get(),ModItems.TUNGSTEN_STEEL_DUST.get());
        addCrushing(crusher,"tungsten",ModItems.TUNGSTEN_INGOT.get(),ModItems.TUNGSTEN_DUST.get());
        addCrushing(crusher,"molybdenum",ModItems.MOLYBDENUM_INGOT.get(),ModItems.MOLYBDENUM_DUST.get());
        addCrushing(crusher,"lithium",ModItems.LITHIUM_INGOT.get(),ModItems.LITHIUM_DUST.get());
        addCrushing(crusher,"nichrome",ModItems.NICHROME_INGOT.get(),ModItems.NICHROME_DUST.get());
        addCrushing(crusher,"magnesium",ModItems.MAGNESIUM_INGOT.get(),ModItems.MAGNESIUM_DUST.get());
        addCrushing(crusher,"battery_alloy",ModItems.BATTERY_ALLOY_INGOT.get(),ModItems.BATTERY_ALLOY_DUST.get());
        addCrushing(crusher,"antimony",ModItems.ANTIMONY_INGOT.get(),ModItems.ANTIMONY_DUST.get());
        addCrushing(crusher,"kanthal",ModItems.KANTHAL_INGOT.get(),ModItems.KANTHAL_DUST.get());
        addCrushing(crusher,"graphene",ModItems.GRAPHENE_INGOT.get(),ModItems.GRAPHENE_DUST.get());
        addCrushing(crusher,"neodymium",ModItems.NEODYMIUM_INGOT.get(),ModItems.NEODYMIUM_DUST.get());
        addCrushing(crusher,"stainless_steel",ModItems.STAINLESS_STEEL_INGOT.get(),ModItems.STAINLESS_STEEL_DUST.get());
        addCrushing(crusher,"electrum",ModItems.ELECTRUM_INGOT.get(),ModItems.ELECTRUM_DUST.get());
        addCrushing(crusher,"computronium",ModItems.COMPUTRONIUM_INGOT.get(),ModItems.COMPUTRONIUM_DUST.get());
        addCrushing(crusher,"tin",ModItems.TIN_INGOT.get(),ModItems.TIN_DUST.get());
        addCrushing(crusher,"brass",ModItems.BRASS_INGOT.get(),ModItems.BRASS_DUST.get());
        addCrushing(crusher,"bronze",ModItems.BRONZE_INGOT.get(),ModItems.BRONZE_DUST.get());
        addCrushing(crusher,"steel",ModItems.STEEL_INGOT.get(),ModItems.STEEL_DUST.get());
        addCrushing(crusher,"gold",Items.GOLD_INGOT,ModItems.GOLD_DUST.get());
        addCrushing(crusher,"copper",Items.COPPER_INGOT,ModItems.COPPER_DUST.get());
        addCrushing(crusher,"iron",Items.IRON_INGOT,ModItems.IRON_DUST.get());
        addCrushing(crusher,"q_ball",ModItems.Q_BALL_INGOT.get(),ModItems.Q_BALL_DUST.get());
        addCrushing(crusher,"cupronickel",ModItems.CUPRONICKEL_INGOT.get(),ModItems.CUPRONICKEL_DUST.get());
        addCrushing(crusher,"invar",ModItems.INVAR_INGOT.get(),ModItems.INVAR_DUST.get());
        addCrushing(crusher,"nickel",ModItems.NICKEL_INGOT.get(),ModItems.NICKEL_DUST.get());
        addCrushing(crusher,"silver",ModItems.SILVER_INGOT.get(),ModItems.SILVER_DUST.get());
        addCrushing(crusher,"zinc",ModItems.ZINC_INGOT.get(),ModItems.ZINC_DUST.get());
        addCrushing(crusher,"aluminum",ModItems.ALUMINUM_INGOT.get(),ModItems.ALUMINUM_DUST.get());
        addCrushing(crusher,"lead",ModItems.LEAD_INGOT.get(),ModItems.LEAD_DUST.get());
        addCrushing(crusher,"solder_alloy",ModItems.SOLDER_ALLOY_INGOT.get(),ModItems.SOLDER_ALLOY_DUST.get());
        addCrushing(crusher,"silicon",ModItems.SILICON_INGOT.get(),ModItems.SILICON_DUST.get());
        crusher.add(new ProcessingRecipe("glass",List.of(exact(Items.GLASS,1)),List.of(),List.of(new ItemStack(ModItems.GLASS_DUST.get())),List.of(),8,100));
        for (var ore : dev.oriontech.neoforge.registry.ModOreProcessing.SOURCES) {
            if (ore.raw() == null) continue;
            var metal = ore.metal();
            var raw = tagged("raw_materials/" + metal, 1, ore.raw().get());
            crusher.add(rawCrushing("raw_" + metal, raw, ore.crushed().get()));
            var blocks = new ArrayList<Item>();
            for (String ns : List.of("minecraft:", "orionstech:")) {
                for (String host : List.of("", "deepslate_")) {
                    var block = optionalItem(ns + host + metal + "_ore");
                    if (block != Items.AIR) blocks.add(block);
                }
            }
            for (var variant : dev.oriontech.neoforge.registry.ModPlanetOres.ORES)
                if (variant.metal().equals(metal)) blocks.add(variant.item().get());
            if (!blocks.isEmpty()) crusher.add(rawCrushing("ore/" + metal,
                    new ProcessingRecipe.ItemInput(blocks, List.of(), 1), ore.crushed().get()));
        }
        var coalDust=new ItemStack(ModItems.COAL_DUST.get());
        crusher.add(new ProcessingRecipe("coal",List.of(exact(Items.COAL,1)),List.of(),List.of(coalDust),List.of(),8,100,List.of(ProcessingRecipe.ChanceOutput.increasing(coalDust,0.2,0.1))));all.put(MachineKind.CRUSHER,List.copyOf(crusher));
        all.put(MachineKind.ELECTROLYZER,List.of(
            new ProcessingRecipe("silicon_from_sand",List.of(tagged("sands",1,Items.SAND)),List.of(),List.of(new ItemStack(ModItems.TINY_SILICON_DUST.get())),List.of(new FluidStack(ModFluids.OXYGEN.get(),500)),32,100),
            new ProcessingRecipe("bronze_dust",List.of(tagged("dusts/bronze",4,ModItems.BRONZE_DUST.get())),List.of(),List.of(new ItemStack(ModItems.TIN_DUST.get()),new ItemStack(ModItems.COPPER_DUST.get(),4)),List.of(),8,80),
            new ProcessingRecipe("water",List.of(),List.of(new FluidStack(Fluids.WATER,3000)),List.of(),List.of(new FluidStack(ModFluids.OXYGEN.get(),1000),new FluidStack(ModFluids.HYDROGEN.get(),2000)),12,160)));
        all.put(MachineKind.MIXER,List.of(
            new ProcessingRecipe("solder_alloy_dust",List.of(tagged("dusts/lead",7,ModItems.LEAD_DUST.get()),tagged("dusts/tin",2,ModItems.TIN_DUST.get())),List.of(),List.of(new ItemStack(ModItems.SOLDER_ALLOY_DUST.get(),9)),List.of(),48,80),
            new ProcessingRecipe("stainless_steel_dust",List.of(exact(ModItems.CHROMIUM_DUST.get(),1),exact(ModItems.MANGANESE_DUST.get(),1),exact(ModItems.IRON_DUST.get(),6),exact(ModItems.NICKEL_DUST.get(),1)),List.of(),List.of(new ItemStack(ModItems.STAINLESS_STEEL_DUST.get(),9)),List.of(),64,100),
            new ProcessingRecipe("kanthal_dust",List.of(exact(ModItems.IRON_DUST.get(),12),exact(ModItems.NICKEL_DUST.get(),3),exact(ModItems.ALUMINUM_DUST.get(),1)),List.of(),List.of(new ItemStack(ModItems.KANTHAL_DUST.get(),16)),List.of(),48,100)));
        var wire=BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gridengineering",dev.gridengineering.registry.ModContent.wireId(dev.gridengineering.block.WireMaterial.COPPER,dev.gridengineering.block.WireGauge.MM_1,dev.gridengineering.block.WireCoating.BARE)));
        if(wire==Items.AIR)throw new IllegalStateException("Missing GE bare 1mm copper wire");
        var bareTin=BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gridengineering",dev.gridengineering.registry.ModContent.wireId(dev.gridengineering.block.WireMaterial.TIN,dev.gridengineering.block.WireGauge.MM_1,dev.gridengineering.block.WireCoating.BARE)));
        if(bareTin==Items.AIR)throw new IllegalStateException("Missing GE bare 1mm tin wire");
        var ironWire=BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gridengineering",dev.gridengineering.registry.ModContent.wireId(dev.gridengineering.block.WireMaterial.IRON,dev.gridengineering.block.WireGauge.MM_1,dev.gridengineering.block.WireCoating.BARE)));
        if(ironWire==Items.AIR)throw new IllegalStateException("Missing GE bare 1mm iron wire");
        var polyethylene=dev.oriontech.neoforge.registry.ModPetroleum.PRODUCTS.stream().filter(product->product.id().equals("polyethylene")).findFirst().orElseThrow().fluid().get();
        all.put(MachineKind.ASSEMBLER,List.of(
            new ProcessingRecipe("wooden_circuit_board",List.of(vanillaTagged("wooden_slabs",1,Items.OAK_SLAB),exact(wire,2),exact(bareTin,2)),List.of(),List.of(new ItemStack(ModItems.WOODEN_CIRCUIT_BOARD.get())),List.of(),16,240),
            new ProcessingRecipe("resistor",List.of(tagged("dusts/coal",1,ModItems.COAL_DUST.get()),exact(wire,2),exact(Items.PAPER,1)),List.of(),List.of(new ItemStack(ModItems.RESISTOR.get(),4)),List.of(),16,240),
            new ProcessingRecipe("diode",List.of(exact(ModItems.SILICON_PLATE.get(),2),exact(ironWire,4)),List.of(new FluidStack(ModFluids.LIQUID_GLASS.get(),72)),List.of(new ItemStack(ModItems.DIODE.get(),8)),List.of(),16,240),
            new ProcessingRecipe("transistor",List.of(exact(ModItems.SILICON_PLATE.get(),2),exact(wire,4),exact(ModItems.ALUMINUM_FOIL.get(),2)),List.of(new FluidStack(polyethylene,72)),List.of(new ItemStack(ModItems.TRANSISTOR.get(),8)),List.of(),64,320),
            new ProcessingRecipe("inductor",List.of(exact(ModItems.IRON_ROD.get(),1),exact(wire,8),exact(ModItems.IRON_RING.get(),2)),List.of(new FluidStack(polyethylene,144)),List.of(new ItemStack(ModItems.INDUCTOR.get(),8)),List.of(),64,320)));
        for (var recipe : WireCoatingRecipes.assemblerRecipes()) append(all, MachineKind.ASSEMBLER, recipe);
        all.put(MachineKind.ALLOY_SMELTER,List.of(new ProcessingRecipe("brass",List.of(metal("tin",1,ModItems.TIN_INGOT.get(),ModItems.TIN_DUST.get()),metal("copper",3,Items.COPPER_INGOT,ModItems.COPPER_DUST.get())),List.of(),List.of(new ItemStack(ModItems.BRASS_INGOT.get(),4)),List.of(),8,120),new ProcessingRecipe("glass_plate",List.of(exact(ModItems.GLASS_DUST.get(),2)),List.of(),List.of(new ItemStack(ModItems.GLASS_PLATE.get())),List.of(),8,120)));
        all.put(MachineKind.CHEMICAL_REACTOR,List.of(new ProcessingRecipe("liquid_rubber",List.of(exact(ModItems.RUBBER_TREE_SAP.get(),9),tagged("dusts/sulfur",1,ModItems.SULFUR_DUST.get())),List.of(),List.of(),List.of(new FluidStack(ModFluids.LIQUID_RUBBER.get(),1728)),8,320)));
        append(all,MachineKind.CHEMICAL_REACTOR,new ProcessingRecipe("ram_lens",List.of(tagged("foils/aluminum",64,ModItems.ALUMINUM_FOIL.get()),exact(ModItems.GLASS_LENS.get(),1)),List.of(new FluidStack(ModFluids.ARGON.get(),500)),List.of(new ItemStack(ModItems.RAM_LENS.get())),List.of(),256,400));
        append(all,MachineKind.CHEMICAL_REACTOR,new ProcessingRecipe("cpu_lens",List.of(tagged("foils/copper",64,ModItems.COPPER_FOIL.get()),exact(ModItems.GLASS_LENS.get(),1)),List.of(new FluidStack(ModFluids.ARGON.get(),500)),List.of(new ItemStack(ModItems.CPU_LENS.get())),List.of(),256,400));
        append(all,MachineKind.CHEMICAL_REACTOR,new ProcessingRecipe("nand_lens",List.of(tagged("foils/silver",64,ModItems.SILVER_FOIL.get()),exact(ModItems.GLASS_LENS.get(),1)),List.of(new FluidStack(ModFluids.ARGON.get(),500)),List.of(new ItemStack(ModItems.NAND_LENS.get())),List.of(),256,400));
        append(all,MachineKind.CHEMICAL_REACTOR,new ProcessingRecipe("pmic_lens",List.of(tagged("foils/nickel",64,ModItems.NICKEL_FOIL.get()),exact(ModItems.GLASS_LENS.get(),1)),List.of(new FluidStack(ModFluids.ARGON.get(),500)),List.of(new ItemStack(ModItems.PMIC_LENS.get())),List.of(),256,400));
        append(all,MachineKind.CHEMICAL_REACTOR,new ProcessingRecipe("asic_lens",List.of(tagged("foils/chromium",64,ModItems.CHROMIUM_FOIL.get()),exact(ModItems.GLASS_LENS.get(),1)),List.of(new FluidStack(ModFluids.ARGON.get(),500)),List.of(new ItemStack(ModItems.ASIC_LENS.get())),List.of(),256,400));
        append(all,MachineKind.CHEMICAL_REACTOR,new ProcessingRecipe("soc_lens",List.of(tagged("foils/molybdenum",64,ModItems.MOLYBDENUM_FOIL.get()),exact(ModItems.GLASS_LENS.get(),1)),List.of(new FluidStack(ModFluids.ARGON.get(),500)),List.of(new ItemStack(ModItems.SOC_LENS.get())),List.of(),256,400));
        append(all,MachineKind.ALLOY_SMELTER,new ProcessingRecipe("cupronickel",List.of(metal("nickel",1,ModItems.NICKEL_INGOT.get(),ModItems.NICKEL_DUST.get()),metal("copper",1,Items.COPPER_INGOT,ModItems.COPPER_DUST.get())),List.of(),List.of(new ItemStack(ModItems.CUPRONICKEL_INGOT.get(),2)),List.of(),8,120));
        append(all,MachineKind.ALLOY_SMELTER,new ProcessingRecipe("invar",List.of(metal("iron",2,Items.IRON_INGOT,ModItems.IRON_DUST.get()),metal("nickel",1,ModItems.NICKEL_INGOT.get(),ModItems.NICKEL_DUST.get())),List.of(),List.of(new ItemStack(ModItems.INVAR_INGOT.get(),3)),List.of(),8,120));
        append(all,MachineKind.ALLOY_SMELTER,new ProcessingRecipe("electrum",List.of(metal("silver",1,ModItems.SILVER_INGOT.get(),ModItems.SILVER_DUST.get()),metal("gold",1,Items.GOLD_INGOT,ModItems.GOLD_DUST.get())),List.of(),List.of(new ItemStack(ModItems.ELECTRUM_INGOT.get(),2)),List.of(),8,120));
        MetalProcessingRecipes.generate(all);
        append(all,MachineKind.EXTRACTOR,new ProcessingRecipe("rubber_log",List.of(new ProcessingRecipe.ItemInput(List.of(dev.oriontech.neoforge.registry.ModRubberTrees.LOG_ITEM.get(),dev.oriontech.neoforge.registry.ModRubberTrees.STRIPPED_LOG_ITEM.get()),List.of(),1)),List.of(),List.of(new ItemStack(ModItems.RUBBER_TREE_SAP.get(),4),new ItemStack(dev.oriontech.neoforge.registry.ModRubberTrees.PLANKS_ITEM.get(),4)),List.of(),4,100));
        append(all,MachineKind.EXTRACTOR,new ProcessingRecipe("rubber/bar",List.of(exact(ModItems.RUBBER_BAR.get(),1)),List.of(),List.of(),List.of(new FluidStack(ModFluids.LIQUID_RUBBER.get(),144)),4,100));
        append(all,MachineKind.EXTRACTOR,new ProcessingRecipe("rubber/plate",List.of(exact(ModItems.RUBBER_PLATE.get(),1)),List.of(),List.of(),List.of(new FluidStack(ModFluids.LIQUID_RUBBER.get(),144)),4,100));
        append(all,MachineKind.EXTRACTOR,new ProcessingRecipe("glass",List.of(exact(Items.GLASS,1)),List.of(),List.of(),List.of(new FluidStack(ModFluids.LIQUID_GLASS.get(),144)),4,100));
        append(all,MachineKind.EXTRACTOR,new ProcessingRecipe("glass/dust",List.of(tagged("dusts/glass",1,ModItems.GLASS_DUST.get())),List.of(),List.of(),List.of(new FluidStack(ModFluids.LIQUID_GLASS.get(),144)),4,100));
        append(all,MachineKind.EXTRACTOR,new ProcessingRecipe("glass/plate",List.of(tagged("plates/glass",1,ModItems.GLASS_PLATE.get())),List.of(),List.of(),List.of(new FluidStack(ModFluids.LIQUID_GLASS.get(),144)),4,100));
        var ingotMold=dev.oriontech.neoforge.registry.ModMolds.FORMS.stream().filter(form->form.id().equals("ingot")).findFirst().orElseThrow().mold().get();
        var plateMold=dev.oriontech.neoforge.registry.ModMolds.FORMS.stream().filter(form->form.id().equals("plate")).findFirst().orElseThrow().mold().get();
        append(all,MachineKind.FLUID_SOLIDIFIER,new ProcessingRecipe("rubber/bar",List.of(catalyst(ingotMold)),List.of(new FluidStack(ModFluids.LIQUID_RUBBER.get(),144)),List.of(new ItemStack(ModItems.RUBBER_BAR.get())),List.of(),4,100));
        append(all,MachineKind.FLUID_SOLIDIFIER,new ProcessingRecipe("glass",List.of(catalyst(ingotMold)),List.of(new FluidStack(ModFluids.LIQUID_GLASS.get(),144)),List.of(new ItemStack(Items.GLASS)),List.of(),4,100));
        append(all,MachineKind.FLUID_SOLIDIFIER,new ProcessingRecipe("glass/plate",List.of(catalyst(plateMold)),List.of(new FluidStack(ModFluids.LIQUID_GLASS.get(),144)),List.of(new ItemStack(ModItems.GLASS_PLATE.get())),List.of(),4,100));
        append(all,MachineKind.EXTRUDER,new ProcessingRecipe("rubber/plate",List.of(tagged("ingots/rubber",1,ModItems.RUBBER_BAR.get()),catalyst(plateMold)),List.of(),List.of(new ItemStack(ModItems.RUBBER_PLATE.get())),List.of(),32,40));
        append(all,MachineKind.ALLOY_SMELTER,new ProcessingRecipe("rubber_bar",List.of(exact(ModItems.RUBBER_TREE_SAP.get(),3),tagged("dusts/sulfur",1,ModItems.SULFUR_DUST.get())),List.of(),List.of(new ItemStack(ModItems.RUBBER_BAR.get(),4)),List.of(),8,120));
        for(var recipe:MachineConstructionRecipes.assembler())append(all,MachineKind.ASSEMBLER,recipe);
        for(var recipe:MachineConstructionRecipes.wires())append(all,MachineKind.WIREMILL,recipe);
        for(var kind:List.of(MachineKind.ORE_WASHER,MachineKind.ORE_CONCENTRATOR,MachineKind.ELECTROLYZER))for(var recipe:OreProcessingRecipes.forMachine(kind))append(all,kind,recipe);
        appendAe2HatchRecipes(all);
        return Collections.unmodifiableMap(all);
    }
    /** Optional AE2 ingredients are looked up only after confirming AE2 is loaded; no hard dependency is introduced. */
    private static void appendAe2HatchRecipes(Map<MachineKind,List<ProcessingRecipe>> all){
        if(!net.neoforged.fml.ModList.get().isLoaded("ae2"))return;
        Item aeInterface=optionalItem("ae2:interface"),engineeringProcessor=optionalItem("ae2:engineering_processor");
        Item hvCasing=optionalItem("orionstech:hv_casing"),hvEmitter=optionalItem("orionstech:hv_emitter");
        Item itemHatch=optionalItem("orionstech:me_item_input_hatch"),fluidHatch=optionalItem("orionstech:me_fluid_input_hatch");
        if(List.of(aeInterface,engineeringProcessor,hvCasing,itemHatch,fluidHatch,hvEmitter).stream().anyMatch(item->item==Items.AIR))return;
        append(all,MachineKind.ASSEMBLER,new ProcessingRecipe("ae2_item_input_hatch",
                List.of(exact(hvCasing,1),exact(aeInterface,2),exact(engineeringProcessor,4),exact(Items.CHEST,4),exact(hvEmitter,1)),
                List.of(),List.of(new ItemStack(itemHatch)),List.of(),512,100));
        append(all,MachineKind.ASSEMBLER,new ProcessingRecipe("ae2_fluid_input_hatch",
                List.of(exact(hvCasing,1),exact(aeInterface,2),exact(engineeringProcessor,4),exact(Items.BUCKET,4),exact(hvEmitter,1)),
                List.of(),List.of(new ItemStack(fluidHatch)),List.of(),512,100));
    }
    private static Item optionalItem(String id){var key=ResourceLocation.parse(id);return BuiltInRegistries.ITEM.containsKey(key)?BuiltInRegistries.ITEM.get(key):Items.AIR;}
    private static void append(Map<MachineKind,List<ProcessingRecipe>> all,MachineKind kind,ProcessingRecipe recipe){
        var recipes=new ArrayList<>(all.getOrDefault(kind,List.of()));recipes.add(recipe);all.put(kind,List.copyOf(recipes));
    }
    private static ProcessingRecipe.ItemInput vanillaTagged(String path,int count,Item fallback){return new ProcessingRecipe.ItemInput(List.of(fallback),List.of(TagKey.create(Registries.ITEM,ResourceLocation.withDefaultNamespace(path))),count);}
    private static ProcessingRecipe rawCrushing(String id, ProcessingRecipe.ItemInput input, Item crushed) {
        var output = new ItemStack(crushed);
        return new ProcessingRecipe(id, List.of(input), List.of(), List.of(output), List.of(), 2, 100,
                List.of(ProcessingRecipe.ChanceOutput.increasing(output, 0.2, 0.1)));
    }
    private static void addCrushing(List<ProcessingRecipe> recipes,String metal,Item ingot,Item dust){recipes.add(new ProcessingRecipe(metal,List.of(tagged("ingots/"+metal,1,ingot)),List.of(),List.of(new ItemStack(dust)),List.of(),2,100));}
}










