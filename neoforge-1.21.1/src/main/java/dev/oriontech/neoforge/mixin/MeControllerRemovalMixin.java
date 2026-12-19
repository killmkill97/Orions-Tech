package dev.oriontech.neoforge.mixin;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(BlockEntity.class)
public abstract class MeControllerRemovalMixin {
    @Inject(method="setRemoved",at=@At("HEAD"))
    private void orionstech$saveMeWork(CallbackInfo ci){if((Object)this instanceof dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity c)dev.oriontech.neoforge.me.MeJobState.capture(c);}
}
