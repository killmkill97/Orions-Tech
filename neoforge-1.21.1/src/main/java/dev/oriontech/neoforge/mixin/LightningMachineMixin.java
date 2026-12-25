package dev.oriontech.neoforge.mixin;

import dev.oriontech.neoforge.machine.MachineHazards;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LightningBolt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightningBolt.class)
public abstract class LightningMachineMixin {
    @Shadow private int life;
    @Shadow private boolean visualOnly;
    @Shadow private BlockPos getStrikePosition() { throw new AssertionError(); }

    @Inject(method = "tick", at = @At("HEAD"))
    private void orionstech$strike(CallbackInfo ci) {
        if (life == 2 && !visualOnly && ((LightningBolt)(Object)this).level() instanceof ServerLevel level) {
            MachineHazards.lightning(level, getStrikePosition());
        }
    }
}
