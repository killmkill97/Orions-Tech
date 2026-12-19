package dev.oriontech.neoforge.mixin;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.multiblock.MultiblockScanResult;
import dev.oriontech.neoforge.drill.FluidDrillRuntime;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(ApiMachineControllerBlockEntity.class)
public abstract class FluidDrillMixin {
    @Inject(method="tickRecipes",at=@At("HEAD"),cancellable=true,remap=false)
    private void orionstech$fluidDrill(ServerLevel level,CallbackInfo callback){var c=(ApiMachineControllerBlockEntity)(Object)this;if(FluidDrillRuntime.owns(c)){FluidDrillRuntime.tick(c,level);callback.cancel();}}
    @Inject(method="scan",at=@At("RETURN"),remap=false)
    private void orionstech$checkFluidDrill(ServerLevel level,CallbackInfoReturnable<MultiblockScanResult> callback){FluidDrillRuntime.afterStructureCheck((ApiMachineControllerBlockEntity)(Object)this);}
    @Inject(method="clearConnectedParts",at=@At("HEAD"),remap=false)
    private void orionstech$discardFluidDrill(Level level,CallbackInfo callback){var c=(ApiMachineControllerBlockEntity)(Object)this;if(FluidDrillRuntime.owns(c))FluidDrillRuntime.cancel(c);}
}

