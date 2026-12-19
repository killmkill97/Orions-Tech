package dev.oriontech.neoforge.mixin;
import dev.oriontech.neoforge.suspensor.SuspensorMovement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.Optional;

@Mixin(LivingEntity.class)
public abstract class SuspensorClimbingMixin {
    @Shadow private Optional<BlockPos> lastClimbablePos;
    @Inject(method="onClimbable",at=@At("RETURN"),cancellable=true)
    private void orionstech$wall(CallbackInfoReturnable<Boolean> result){
        if(!result.getReturnValueZ()&&(Object)this instanceof Player player&&SuspensorMovement.wall(player)){lastClimbablePos=Optional.of(player.blockPosition());result.setReturnValue(true);}
    }
    @Inject(method="handleRelativeFrictionAndCalculateMovement",at=@At("RETURN"),cancellable=true)
    private void orionstech$hold(Vec3 input,float friction,CallbackInfoReturnable<Vec3> result){
        if((Object)this instanceof Player player&&player.isShiftKeyDown()&&SuspensorMovement.wall(player)){var v=result.getReturnValue();result.setReturnValue(new Vec3(v.x,0,v.z));}
    }
}
