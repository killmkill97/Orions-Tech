package dev.oriontech.neoforge.mixin;

import dev.oriontech.neoforge.block.FrameClimbing;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import java.util.Optional;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class FrameClimbingMixin {
    @Shadow private Optional<BlockPos> lastClimbablePos;
    @Inject(method="onClimbable",at=@At("RETURN"),cancellable=true)
    private void orionstech$frameSide(CallbackInfoReturnable<Boolean> callback){
        var entity=(LivingEntity)(Object)this;
        if(callback.getReturnValueZ()||entity.isSpectator())return;
        var frame=FrameClimbing.touchingFrame(entity.level(),entity.getBoundingBox());
        if(frame.isPresent()){lastClimbablePos=frame;callback.setReturnValue(true);}
    }
}
