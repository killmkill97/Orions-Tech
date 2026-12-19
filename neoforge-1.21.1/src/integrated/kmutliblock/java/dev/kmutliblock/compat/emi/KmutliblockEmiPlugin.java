package dev.kmutliblock.compat.emi;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.kmutliblock.registry.ApiContent;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Keeps coils available to multiblock definitions without listing them as general EMI items. */
@EmiEntrypoint
public final class KmutliblockEmiPlugin implements EmiPlugin {
    @Override
    public void register(EmiRegistry registry) {
        Set<Item> coilItems = new HashSet<>();
        ApiContent.COILS.values().forEach(coil -> coilItems.add(coil.get().asItem()));
        registry.removeEmiStacks(stack -> {
            ItemStack itemStack = stack.getItemStack();
            return !itemStack.isEmpty() && coilItems.contains(itemStack.getItem());
        });
    }
}
