package dev.oriontech.neoforge.mixin;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep the desktop cursor free across world loads, screen changes and focus transitions. */
@Mixin(MouseHandler.class)
public abstract class AutomatedClientMouseMixin {
    @Inject(method = {"grabMouse", "releaseMouse"}, at = @At("HEAD"), cancellable = true, require = 2)
    private void orionstech$keepTestCursorFree(CallbackInfo callback) {
        if (Boolean.getBoolean("orionstech.automatedClient")) callback.cancel();
    }
}
