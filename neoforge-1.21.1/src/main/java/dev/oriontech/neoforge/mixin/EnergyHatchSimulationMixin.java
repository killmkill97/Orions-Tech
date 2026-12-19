package dev.oriontech.neoforge.mixin;

import dev.kmutliblock.block.entity.EnergyInputHatchBlockEntity;
import dev.oriontech.neoforge.compat.HatchPowerSimulation;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=EnergyInputHatchBlockEntity.class,remap=false)
public abstract class EnergyHatchSimulationMixin {
    @Inject(method="receiveInternalPower(Lnet/minecraft/core/Direction;JJZ)J",at=@At("HEAD"),cancellable=true,remap=false)
    private void orionstech$probeCapacity(Direction side,long amount,long voltage,boolean simulate,CallbackInfoReturnable<Long> result) {
        var hatch=(EnergyInputHatchBlockEntity)(Object)this;
        long offered=HatchPowerSimulation.offer(hatch,amount,simulate);
        // Re-enter with the bounded probe so failed state, voltage and remaining space stay under the native checks.
        if(offered!=amount)result.setReturnValue(hatch.receiveInternalPower(side,offered,voltage,true));
    }
}
