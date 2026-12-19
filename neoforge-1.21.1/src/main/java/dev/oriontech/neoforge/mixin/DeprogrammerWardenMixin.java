package dev.oriontech.neoforge.mixin;

import dev.oriontech.neoforge.deprogrammer.DeprogrammerTags;
import dev.oriontech.neoforge.deprogrammer.HostileEntityDeprogrammerRuntime;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 워든은 일반 Mob 타깃 필드 대신 Brain과 분노 관리자를 사용하므로 별도 처리한다. */
@Mixin(Warden.class)
public abstract class DeprogrammerWardenMixin {
    @Inject(method = "canTargetEntity", at = @At("HEAD"), cancellable = true)
    private void orionstech$rejectProtectedPlayer(Entity candidate, CallbackInfoReturnable<Boolean> callback) {
        Warden warden = (Warden) (Object) this;
        if (!warden.getType().is(DeprogrammerTags.SOPHONTS)
                && candidate instanceof Player player
                && HostileEntityDeprogrammerRuntime.hasDevice(player)) {
            callback.setReturnValue(false);
        }
    }

    @Inject(method = "customServerAiStep", at = @At("HEAD"))
    private void orionstech$clearBrainTargetsBeforeTick(CallbackInfo callback) {
        Warden warden = (Warden) (Object) this;
        if (warden.level().isClientSide || warden.getType().is(DeprogrammerTags.SOPHONTS)) return;

        Brain<?> brain = warden.getBrain();
        LivingEntity attackTarget = brain.getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null);
        LivingEntity roarTarget = brain.getMemory(MemoryModuleType.ROAR_TARGET).orElse(null);
        clearIfProtected(warden, brain, attackTarget, MemoryModuleType.ATTACK_TARGET);
        clearIfProtected(warden, brain, roarTarget, MemoryModuleType.ROAR_TARGET);

        // getTarget()가 Brain을 통해 반환되는 경우도 명시적으로 비워 둔다.
        if (warden.getTarget() instanceof Player player && HostileEntityDeprogrammerRuntime.hasDevice(player)) {
            warden.clearAnger(player);
            brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
            brain.eraseMemory(MemoryModuleType.ROAR_TARGET);
        }
    }

    private static <T extends LivingEntity> void clearIfProtected(
            Warden warden, Brain<?> brain, LivingEntity candidate, MemoryModuleType<T> memory) {
        if (candidate instanceof Player player && HostileEntityDeprogrammerRuntime.hasDevice(player)) {
            warden.clearAnger(player);
            brain.eraseMemory(memory);
        }
    }
}
