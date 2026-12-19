package dev.oriontech.neoforge.mixin;

import dev.oriontech.neoforge.deprogrammer.DeprogrammerTags;
import dev.oriontech.neoforge.deprogrammer.HostileEntityDeprogrammerRuntime;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 바닐라 AI의 공통 타깃 후보 판정에서 장치를 든 플레이어를 제외한다. */
@Mixin(TargetingConditions.class)
public abstract class DeprogrammerTargetingConditionsMixin {
    @Inject(method = "test", at = @At("HEAD"), cancellable = true)
    private void orionstech$rejectProtectedPlayer(LivingEntity source, LivingEntity candidate, CallbackInfoReturnable<Boolean> callback) {
        if (source instanceof Mob mob
                && !mob.level().isClientSide
                && !mob.getType().is(DeprogrammerTags.SOPHONTS)
                && candidate instanceof Player player
                && HostileEntityDeprogrammerRuntime.hasDevice(player)) {
            callback.setReturnValue(false);
        }
    }
}
