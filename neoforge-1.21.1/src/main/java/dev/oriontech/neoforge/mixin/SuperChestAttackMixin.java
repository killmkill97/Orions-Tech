package dev.oriontech.neoforge.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.oriontech.neoforge.client.SuperChestFrontInput;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Minecraft.class)
public abstract class SuperChestAttackMixin {
    // Only the second call is vanilla's held-use repeat. Leave actual key presses alone.
    @WrapWithCondition(method="handleKeybinds",at=@At(value="INVOKE",target="Lnet/minecraft/client/Minecraft;startUseItem()V",ordinal=1))
    private boolean orionstech$repeatUse(Minecraft mc){return SuperChestFrontInput.frontChest(mc)==null;}
    @Inject(method="startAttack",at=@At("HEAD"),cancellable=true)
    private void orionstech$drawerAttack(CallbackInfoReturnable<Boolean> ci){if(SuperChestFrontInput.intercept(true,true))ci.setReturnValue(false);}
    @Inject(method="continueAttack",at=@At("HEAD"),cancellable=true)
    private void orionstech$drawerHold(boolean attackDown,CallbackInfo ci){if(SuperChestFrontInput.intercept(attackDown,false))ci.cancel();}
}
