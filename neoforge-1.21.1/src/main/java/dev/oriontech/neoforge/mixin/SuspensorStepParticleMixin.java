package dev.oriontech.neoforge.mixin;

import dev.oriontech.neoforge.vfx.FogSwarmManager;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 충돌 계산으로 실제 높아진 이동만 관찰한다. 이동량과 스텝 높이는 바꾸지 않는다. */
@Mixin(LocalPlayer.class)
public abstract class SuspensorStepParticleMixin {
    @Unique private Vec3 orionstech$stepStart;

    @Inject(method="move", at=@At("HEAD"))
    private void orionstech$beforeMove(MoverType type, Vec3 motion, CallbackInfo ci) {
        if (type == MoverType.SELF) orionstech$stepStart = ((LocalPlayer)(Object)this).position();
    }

    @Inject(method="move", at=@At("RETURN"))
    private void orionstech$afterMove(MoverType type, Vec3 motion, CallbackInfo ci) {
        if (type != MoverType.SELF || orionstech$stepStart == null) return;
        LocalPlayer player = (LocalPlayer)(Object)this;
        double rise = player.getY() - orionstech$stepStart.y;
        if (rise > Math.max(0, motion.y) + 1.0E-5) {
            FogSwarmManager.stepped(player, orionstech$stepStart);
        }
        orionstech$stepStart = null;
    }
}
