package dev.oriontech.neoforge.superstorage;

import dev.kmutliblock.block.FluidHatchBlock;
import dev.kmutliblock.block.ItemBusBlock;
import dev.kmutliblock.registry.ApiContent;
import dev.oriontech.neoforge.registry.ModSuperStorage;
import dev.oriontech.neoforge.registry.ModTanks;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/** Assembler outputs have no inherited components. Never consume the contents of an upgrade ingredient. */
public final class SuperHatchAssembly {
    private SuperHatchAssembly() {}

    public static boolean accepts(ItemStack result, ItemStack ingredient) {
        if (!(result.getItem() instanceof BlockItem item)) return true;
        if (item.getBlock() instanceof ItemBusBlock bus && bus.bulkCapacity() > 0) {
            var chest = ingredient.get(ModSuperStorage.CHEST_CONTENT.get());
            if (chest != null && chest.copyTag().getInt("Count") > 0) return false;
            var busData = ingredient.get(DataComponents.BLOCK_ENTITY_DATA);
            return busData == null || busData.copyTag().getList("Items", Tag.TAG_COMPOUND).isEmpty();
        }
        if (item.getBlock() instanceof FluidHatchBlock hatch
                && ApiContent.SUPER_FLUID_HATCHES.stream().anyMatch(block -> block.get() == hatch)) {
            var tank = ingredient.get(ModTanks.CONTENT.get());
            if (tank != null && !tank.isEmpty()) return false;
            var hatchData = ingredient.get(DataComponents.BLOCK_ENTITY_DATA);
            return hatchData == null || hatchData.copyTag().getInt("Amount") == 0;
        }
        return true;
    }
}
