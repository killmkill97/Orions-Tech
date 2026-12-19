package dev.oriontech.neoforge.mixin;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.oriontech.neoforge.tool.MachineWorkControl;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ApiMachineControllerBlockEntity.class)
public abstract class MachinePauseMixin {
    @Inject(method="tickRecipes",at=@At("HEAD"),cancellable=true,remap=false)
    private void orionstech$pauseRecipes(ServerLevel level,CallbackInfo callback){
        if(MachineWorkControl.holdController((ApiMachineControllerBlockEntity)(Object)this))callback.cancel();
    }
}
