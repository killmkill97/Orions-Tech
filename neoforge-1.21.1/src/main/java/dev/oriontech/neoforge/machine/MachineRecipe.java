package dev.oriontech.neoforge.machine;

import net.minecraft.world.item.Item;

public record MachineRecipe(Item input, Item output, int outputCount, int fePerTick, int duration) {
    public PowerTier tier() { return PowerTier.forRecipePower(fePerTick); }
}
