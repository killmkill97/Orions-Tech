package dev.oriontech.neoforge.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.oriontech.neoforge.client.WrenchRotationInput;
import dev.oriontech.neoforge.client.SuperChestFrontInput;
import dev.oriontech.neoforge.tool.MachineRotation;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Minecraft.class)
public abstract class BlockInteractionMixin {
    // Only the second call is vanilla's held-use repeat. Leave actual key presses alone.
    @WrapWithCondition(method="handleKeybinds",at=@At(value="INVOKE",target="Lnet/minecraft/client/Minecraft;startUseItem()V",ordinal=1))
    private boolean orionstech$repeatUse(Minecraft mc) {
        if (mc.player != null && mc.level != null && MachineRotation.showing(mc.player)
                && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && dev.oriontech.neoforge.hatch.HatchConversions.convertible(mc.level.getBlockState(hit.getBlockPos()))) return false;
        return SuperChestFrontInput.frontChest(mc) == null;
    }
    @Inject(method="startAttack",at=@At("HEAD"),cancellable=true)
    private void orionstech$blockAttack(CallbackInfoReturnable<Boolean> ci) {
        if (WrenchRotationInput.intercept(true, true) || SuperChestFrontInput.intercept(true, true)) ci.setReturnValue(false);
    }
    @Inject(method="continueAttack",at=@At("HEAD"),cancellable=true)
    private void orionstech$blockHold(boolean attackDown, CallbackInfo ci) {
        if (WrenchRotationInput.intercept(attackDown, false) || SuperChestFrontInput.intercept(attackDown, false)) ci.cancel();
    }
}
