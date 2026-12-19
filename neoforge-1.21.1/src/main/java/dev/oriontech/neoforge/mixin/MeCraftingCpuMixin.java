package dev.oriontech.neoforge.mixin;

import java.util.UUID;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Optional AE2 hooks: input ownership is recorded at provider push and checked before CPU cancellation. */
@Pseudo
@Mixin(targets="appeng.crafting.execution.CraftingCpuLogic",remap=false)
public abstract class MeCraftingCpuMixin {
    @Unique private UUID orionstech$previousCraft;

    @Inject(method="executeCrafting",at=@At("HEAD"))
    private void orionstech$enterJob(CallbackInfoReturnable<Integer> cir) {
        orionstech$previousCraft=dev.oriontech.neoforge.me.ae2.AeCraftingContext.enter(this);
    }

    @Inject(method="executeCrafting",at=@At("RETURN"))
    private void orionstech$leaveJob(CallbackInfoReturnable<Integer> cir) {
        dev.oriontech.neoforge.me.ae2.AeCraftingContext.leave(orionstech$previousCraft);
        orionstech$previousCraft=null;
    }

    @Inject(method="cancel",at=@At("HEAD"),cancellable=true)
    private void orionstech$returnUnusedInputs(CallbackInfo ci) {
        if(!dev.oriontech.neoforge.me.ae2.AeCraftingCancellation.allowCancel(this)) ci.cancel();
    }

    @Inject(method="tickCraftingLogic",at=@At("HEAD"),cancellable=true)
    private void orionstech$retryDeferredCancel(CallbackInfo ci) {
        if(dev.oriontech.neoforge.me.ae2.AeCraftingCancellation.retryDeferred(this)) ci.cancel();
    }

    @Inject(method="insert",at=@At("HEAD"),cancellable=true)
    private void orionstech$holdResultsDuringDeferredCancel(CallbackInfoReturnable<Long> cir) {
        if(dev.oriontech.neoforge.me.ae2.AeCraftingCancellation.isDeferred(this)) cir.setReturnValue(0L);
    }
}
