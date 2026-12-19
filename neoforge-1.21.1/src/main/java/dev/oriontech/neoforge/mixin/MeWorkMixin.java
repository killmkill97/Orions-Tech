package dev.oriontech.neoforge.mixin;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.me.*;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ApiMachineControllerBlockEntity.class)
public abstract class MeWorkMixin {
    @Inject(method="tickRecipes",at=@At("HEAD"),remap=false)
    private void orionstech$resume(ServerLevel level,CallbackInfo ci){MeJobState.beforeTick((ApiMachineControllerBlockEntity)(Object)this);}
    @Inject(method="tickRecipes",at=@At("RETURN"),remap=false)
    private void orionstech$save(ServerLevel level,CallbackInfo ci){MeJobState.capture((ApiMachineControllerBlockEntity)(Object)this);}
    @Inject(method="clearActiveRecipe",at=@At("HEAD"),remap=false)
    private void orionstech$suspend(CallbackInfo ci){var c=(ApiMachineControllerBlockEntity)(Object)this;MeJobState.capture(c);c.getPersistentData().remove(MeJobState.ORIGIN);}
}
