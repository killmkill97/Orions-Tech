package dev.oriontech.neoforge.machine;

import dev.gridengineering.block.WireCoating;
import dev.gridengineering.block.WireGauge;
import dev.gridengineering.block.WireMaterial;
import dev.gridengineering.registry.ModContent;
import dev.oriontech.neoforge.registry.ModItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import java.util.ArrayList;
import java.util.List;

/** 기존 벤더/와이어밀 단일 입출력 명세. 전체 기계 실행 명세는 ProcessingRecipes에서 합친다. */
public final class MachineRecipes {
    public static final int BASE_POWER = 8;
    public static final int BASE_DURATION = 100;
    private static final List<MachineRecipe> BENDER = List.of(
            new MachineRecipe(ModItems.TITANIUM_INGOT.get(),ModItems.TITANIUM_PLATE.get(),1,BASE_POWER,BASE_DURATION),
            new MachineRecipe(ModItems.TUNGSTEN_STEEL_INGOT.get(),ModItems.TUNGSTEN_STEEL_PLATE.get(),1,BASE_POWER,BASE_DURATION),
            new MachineRecipe(ModItems.TUNGSTEN_INGOT.get(),ModItems.TUNGSTEN_PLATE.get(),1,BASE_POWER,BASE_DURATION),
            new MachineRecipe(ModItems.LITHIUM_INGOT.get(),ModItems.LITHIUM_PLATE.get(),1,BASE_POWER,BASE_DURATION),
            new MachineRecipe(ModItems.NICHROME_INGOT.get(),ModItems.NICHROME_PLATE.get(),1,BASE_POWER,BASE_DURATION),
            new MachineRecipe(ModItems.MAGNESIUM_INGOT.get(),ModItems.MAGNESIUM_PLATE.get(),1,BASE_POWER,BASE_DURATION),
            new MachineRecipe(ModItems.BATTERY_ALLOY_INGOT.get(),ModItems.BATTERY_ALLOY_PLATE.get(),1,BASE_POWER,BASE_DURATION),
            new MachineRecipe(ModItems.KANTHAL_INGOT.get(),ModItems.KANTHAL_PLATE.get(),1,BASE_POWER,BASE_DURATION),
            new MachineRecipe(ModItems.GRAPHENE_INGOT.get(),ModItems.GRAPHENE_PLATE.get(),1,BASE_POWER,BASE_DURATION),
            new MachineRecipe(ModItems.STAINLESS_STEEL_INGOT.get(),ModItems.STAINLESS_STEEL_PLATE.get(),1,BASE_POWER,BASE_DURATION),
            new MachineRecipe(ModItems.ELECTRUM_INGOT.get(),ModItems.ELECTRUM_PLATE.get(),1,BASE_POWER,BASE_DURATION),
            new MachineRecipe(ModItems.COMPUTRONIUM_INGOT.get(),ModItems.COMPUTRONIUM_PLATE.get(),1,BASE_POWER,BASE_DURATION),
            new MachineRecipe(ModItems.ALUMINUM_INGOT.get(),ModItems.ALUMINUM_PLATE.get(),1,BASE_POWER,BASE_DURATION),
            new MachineRecipe(ModItems.SILICON_INGOT.get(),ModItems.SILICON_PLATE.get(),1,BASE_POWER,BASE_DURATION),
            new MachineRecipe(ModItems.CUPRONICKEL_INGOT.get(), ModItems.CUPRONICKEL_PLATE.get(), 1, BASE_POWER, BASE_DURATION),
            new MachineRecipe(ModItems.INVAR_INGOT.get(), ModItems.INVAR_PLATE.get(), 1, BASE_POWER, BASE_DURATION),
            new MachineRecipe(ModItems.NICKEL_INGOT.get(), ModItems.NICKEL_PLATE.get(), 1, BASE_POWER, BASE_DURATION),
            new MachineRecipe(ModItems.SILVER_INGOT.get(), ModItems.SILVER_PLATE.get(), 1, BASE_POWER, BASE_DURATION),
            new MachineRecipe(ModItems.ZINC_INGOT.get(), ModItems.ZINC_PLATE.get(), 1, BASE_POWER, BASE_DURATION),
            new MachineRecipe(ModItems.BRONZE_INGOT.get(), ModItems.BRONZE_PLATE.get(), 1, BASE_POWER, BASE_DURATION),
            new MachineRecipe(ModItems.TIN_INGOT.get(), ModItems.TIN_PLATE.get(), 1, BASE_POWER, BASE_DURATION),
            new MachineRecipe(ModItems.BRASS_INGOT.get(), ModItems.BRASS_PLATE.get(), 1, BASE_POWER, BASE_DURATION),
            new MachineRecipe(net.minecraft.world.item.Items.GOLD_INGOT, ModItems.GOLD_PLATE.get(), 1, BASE_POWER, BASE_DURATION),
            new MachineRecipe(net.minecraft.world.item.Items.COPPER_INGOT, ModItems.COPPER_PLATE.get(), 1, BASE_POWER, BASE_DURATION),
            new MachineRecipe(net.minecraft.world.item.Items.IRON_INGOT, ModItems.IRON_PLATE.get(), 1, BASE_POWER, BASE_DURATION),
            new MachineRecipe(ModItems.STEEL_INGOT.get(), ModItems.STEEL_PLATE.get(), 1, BASE_POWER, BASE_DURATION));
    private static final List<MachineRecipe> WIREMILL = wireRecipes();
    private MachineRecipes() {}
    public static List<MachineRecipe> forMachine(MachineKind kind) {
        return switch (kind) {
            case BENDER -> BENDER;
            case WIREMILL -> WIREMILL;
            case COMPRESSOR, ELECTROLYZER, CHEMICAL_REACTOR, MIXER, ALLOY_SMELTER, ASSEMBLER, CRUSHER, LATHE, EXTRUDER, EXTRACTOR, FLUID_SOLIDIFIER, CIRCUIT_ASSEMBLER, ORE_WASHER, ORE_CONCENTRATOR, DISASSEMBLER, ROCK_GENERATOR -> List.of();
        };
    }
    public static MachineRecipe find(MachineKind kind, Item input) {
        return forMachine(kind).stream().filter(recipe -> recipe.input() == input).findFirst().orElse(null);
    }
    private static List<MachineRecipe> wireRecipes() {
        List<MachineRecipe> recipes = new ArrayList<>();
        addWireRecipe(recipes, ModItems.STEEL_INGOT.get(), WireMaterial.STEEL);
        addWireRecipe(recipes, ModItems.ELECTRUM_INGOT.get(), WireMaterial.ELECTRUM);
        addWireRecipe(recipes, net.minecraft.world.item.Items.GOLD_INGOT, WireMaterial.GOLD);
        addWireRecipe(recipes, ModItems.TIN_INGOT.get(), WireMaterial.TIN);
        addWireRecipe(recipes, net.minecraft.world.item.Items.COPPER_INGOT, WireMaterial.COPPER);
        addWireRecipe(recipes, net.minecraft.world.item.Items.IRON_INGOT, WireMaterial.IRON);
        addWireRecipe(recipes, ModItems.NICKEL_INGOT.get(), WireMaterial.NICKEL);
        return List.copyOf(recipes);
    }
    private static void addWireRecipe(List<MachineRecipe> recipes, Item input, WireMaterial material) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("gridengineering",
                ModContent.wireId(material, WireGauge.MM_1, WireCoating.BARE));
        Item output = BuiltInRegistries.ITEM.get(id);
        if (output != net.minecraft.world.item.Items.AIR) {
            recipes.add(new MachineRecipe(input, output, 2, BASE_POWER, BASE_DURATION));
        }
    }
}










