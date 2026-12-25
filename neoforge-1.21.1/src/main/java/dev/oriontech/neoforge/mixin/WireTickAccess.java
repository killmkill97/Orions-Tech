package dev.oriontech.neoforge.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "dev.gridengineering.energy.WireEnergyTransfer$NetworkTickState", remap = false)
public interface WireTickAccess {
    @Accessor("burned") boolean orionstech$burned();
}
