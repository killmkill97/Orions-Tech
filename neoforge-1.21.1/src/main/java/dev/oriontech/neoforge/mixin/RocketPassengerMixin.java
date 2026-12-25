package dev.oriontech.neoforge.mixin;

import dev.spacedcore.rocket.RocketEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class RocketPassengerMixin {
    // Block rider input only. Dimension transfers, logout and vehicle removal must still detach.
    @Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
    private void orionstech$lockFlightSeat(CallbackInfoReturnable<Boolean> result) {
        Player player = (Player) (Object) this;
        if (!player.level().isClientSide && player.getVehicle() instanceof RocketEntity rocket
                && rocket.passengerLocked()) result.setReturnValue(false);
    }
}
