package dev.oriontech.neoforge.mixin;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.recipe.MultiblockRecipe;
import dev.oriontech.neoforge.ebf.EbfRuntime;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** EBF의 코일/티어 조건을 API의 재료 소비 전에 적용한다. 다른 기계는 건드리지 않는다. */
@Mixin(ApiMachineControllerBlockEntity.class)
public abstract class EbfRecipeGateMixin {
    @Inject(method="canConsumeInputs",at=@At("HEAD"),cancellable=true,remap=false)
    private void orionstech$coilGate(ServerLevel level,MultiblockRecipe recipe,CallbackInfoReturnable<Boolean> result){
        var controller=(ApiMachineControllerBlockEntity)(Object)this;
        if(dev.oriontech.neoforge.tool.MachineWorkControl.supports(controller)&&dev.oriontech.neoforge.tool.MachineWorkControl.paused(controller)){result.setReturnValue(false);return;}
        if(dev.oriontech.neoforge.distillation.TowerRuntime.owns(controller)&&!dev.oriontech.neoforge.distillation.TowerRuntime.allowed(controller,recipe))result.setReturnValue(false);
        if(EbfRuntime.owns(controller)&&!EbfRuntime.allowed(controller,recipe))result.setReturnValue(false);
    }
}


