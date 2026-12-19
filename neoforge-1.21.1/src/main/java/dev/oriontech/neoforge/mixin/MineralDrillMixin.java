package dev.oriontech.neoforge.mixin;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.multiblock.MultiblockScanResult;
import dev.oriontech.neoforge.drill.MineralDrillRuntime;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(ApiMachineControllerBlockEntity.class)
public abstract class MineralDrillMixin {
    @Inject(method="tickRecipes",at=@At("HEAD"),cancellable=true,remap=false)
    private void orionstech$drill(ServerLevel level,CallbackInfo callback){var c=(ApiMachineControllerBlockEntity)(Object)this;if(MineralDrillRuntime.owns(c)){MineralDrillRuntime.tick(c,level);callback.cancel();}}
    @Inject(method="scan",at=@At("RETURN"),remap=false)
    private void orionstech$checkDrill(ServerLevel level,CallbackInfoReturnable<MultiblockScanResult> callback){MineralDrillRuntime.afterStructureCheck((ApiMachineControllerBlockEntity)(Object)this);}
    @Inject(method="clearConnectedParts",at=@At("HEAD"),remap=false)
    private void orionstech$discardDrill(Level level,CallbackInfo callback){var c=(ApiMachineControllerBlockEntity)(Object)this;if(MineralDrillRuntime.owns(c))MineralDrillRuntime.cancel(c);}
}
