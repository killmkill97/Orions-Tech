package dev.oriontech.neoforge.mixin;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.multiblock.MultiblockScanResult;
import dev.oriontech.neoforge.largefurnace.LargeFurnaceRuntime;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(ApiMachineControllerBlockEntity.class)
public abstract class LargeFurnaceMixin {
    @Inject(method="tickRecipes",at=@At("HEAD"),cancellable=true,remap=false)
    private void orionstech$largeFurnace(ServerLevel level,CallbackInfo callback){
        var c=(ApiMachineControllerBlockEntity)(Object)this;if(LargeFurnaceRuntime.owns(c)){LargeFurnaceRuntime.tick(c,level);callback.cancel();}
    }
    @Inject(method="scan",at=@At("RETURN"),remap=false)
    private void orionstech$checkBatch(ServerLevel level,CallbackInfoReturnable<MultiblockScanResult> callback){LargeFurnaceRuntime.afterStructureCheck((ApiMachineControllerBlockEntity)(Object)this);}
    @Inject(method="clearConnectedParts",at=@At("HEAD"),remap=false)
    private void orionstech$discardBatch(Level level,CallbackInfo callback){var c=(ApiMachineControllerBlockEntity)(Object)this;if(LargeFurnaceRuntime.owns(c))LargeFurnaceRuntime.cancel(c);}
}
