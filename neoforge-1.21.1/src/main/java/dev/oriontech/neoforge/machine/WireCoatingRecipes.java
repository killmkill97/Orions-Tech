package dev.oriontech.neoforge.machine;

import dev.oriontech.neoforge.registry.ModFluids;
import dev.oriontech.neoforge.registry.ModPetroleum;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;

import static dev.oriontech.neoforge.machine.ProcessingRecipe.ItemInput.exact;

/** 등록된 무피복선/피복선 쌍에서 조립기용 피복 레시피를 생성한다. */
final class WireCoatingRecipes {
    private static final int FE_PER_TICK = 8;
    private static final int DURATION_TICKS = 100;
    private static final int PAPER_COATED_FLUID_MB = 18;
    private static final int RUBBER_COATED_FLUID_MB = 36;

    private WireCoatingRecipes() {}

    static List<ProcessingRecipe> assemblerRecipes() {
        var recipes = new ArrayList<ProcessingRecipe>();
        var ids = BuiltInRegistries.ITEM.keySet().stream()
                .filter(id -> id.getNamespace().equals("gridengineering") || id.getNamespace().equals("orionstech"))
                .filter(id -> id.getPath().startsWith("coated_") && id.getPath().contains("_wire"))
                .sorted()
                .toList();

        for (var coatedId : ids) {
            String coatedPath = coatedId.getPath();
            String barePath = coatedPath.substring("coated_".length());
            var bareId = ResourceLocation.fromNamespaceAndPath(coatedId.getNamespace(), barePath);
            if (!BuiltInRegistries.ITEM.containsKey(bareId)) continue;

            if (!isSupportedWireGauge(barePath)) continue;
            Item bareWire = BuiltInRegistries.ITEM.get(bareId);
            Item coatedWire = BuiltInRegistries.ITEM.get(coatedId);
            if (bareWire == Items.AIR || coatedWire == Items.AIR) continue;

            String recipeKey = coatedId.getNamespace() + "/" + coatedPath;
            int rubberAmount = fluidAmount(coatedId);
            recipes.add(coating(recipeKey, bareWire, coatedWire, new FluidStack(ModFluids.LIQUID_RUBBER.get(), rubberAmount)));
            recipes.add(coating(recipeKey, bareWire, coatedWire, new FluidStack(ModPetroleum.SBR.fluid().get(), rubberAmount / 2)));
        }
        return List.copyOf(recipes);
    }

    private static ProcessingRecipe coating(String key, Item bare, Item coated, FluidStack fluid) {
        String material = BuiltInRegistries.FLUID.getKey(fluid.getFluid()).getPath();
        return new ProcessingRecipe("wire_coating/" + material + "/" + key, List.of(exact(bare, 1)), List.of(fluid),
                List.of(new net.minecraft.world.item.ItemStack(coated)), List.of(), FE_PER_TICK, DURATION_TICKS);
    }

    /** 종이 피복 제작법을 쓰는 백동선과 고무판 피복선을 같은 액체 고무량 규칙에 연결한다. */
    private static int fluidAmount(ResourceLocation coatedId) {
        boolean paperCoated = coatedId.getNamespace().equals("orionstech")
                && coatedId.getPath().startsWith("coated_cupronickel_wire");
        return paperCoated ? PAPER_COATED_FLUID_MB : RUBBER_COATED_FLUID_MB;
    }

    /** 현재 등록된 지원 규격의 쌍만 조립기 레시피로 만든다. */
    private static boolean isSupportedWireGauge(String barePath) {
        return barePath.endsWith("_16mm") || barePath.endsWith("_8mm")
                || barePath.endsWith("_4mm") || barePath.endsWith("_2mm")
                || barePath.endsWith("_wire");
    }
}
