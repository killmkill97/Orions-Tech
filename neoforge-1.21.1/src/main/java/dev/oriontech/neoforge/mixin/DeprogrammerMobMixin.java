package dev.oriontech.neoforge.mixin;

import dev.oriontech.neoforge.deprogrammer.DeprogrammerTags;
import dev.oriontech.neoforge.deprogrammer.HostileEntityDeprogrammerRuntime;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 타깃 선택기와 행동 목표가 실행되기 전에 기존 플레이어 타깃을 지운다. */
@Mixin(Mob.class)
public abstract class DeprogrammerMobMixin {
    @Inject(method = "serverAiStep", at = @At("HEAD"))
    private void orionstech$clearProtectedTargetBeforeAi(CallbackInfo callback) {
        Mob mob = (Mob) (Object) this;
        if (!mob.level().isClientSide && !mob.getType().is(DeprogrammerTags.SOPHONTS)
                && mob.getTarget() instanceof Player player
                && HostileEntityDeprogrammerRuntime.hasDevice(player)) {
            mob.setTarget(null);
        }
    }
}
