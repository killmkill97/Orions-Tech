package dev.oriontech.neoforge.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.oriontech.neoforge.bubble.VoidBubbleItem;
import dev.oriontech.neoforge.client.VoidBubbleDistortion;
import dev.oriontech.neoforge.wormhole.WormholeItem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** EMI shares the inventory screen with ordinary slots. Scope the size change to its own item draws. */
@Pseudo
@Mixin(targets = "dev.emi.emi.api.stack.ItemEmiStack", remap = false)
public abstract class EmiLensIconMixin {
    @Shadow @Final private Item item;

    // These two models are empty. EMI's baked-quad batch skips their item decorators.
    @ModifyReturnValue(method = "isUnbatchable", at = @At("RETURN"), require = 0)
    private boolean orionstech$keepLensDecoration(boolean original) {
        return original || item instanceof WormholeItem || item instanceof VoidBubbleItem;
    }

    @WrapOperation(method = "render", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V"))
    private void orionstech$drawLens(GuiGraphics graphics, Font font, ItemStack stack, int x, int y,
                                     String label, Operation<Void> original) {
        if (stack.getItem() instanceof WormholeItem || stack.getItem() instanceof VoidBubbleItem) {
            VoidBubbleDistortion.withEmiIcon(() -> original.call(graphics, font, stack, x, y, label));
        } else {
            original.call(graphics, font, stack, x, y, label);
        }
    }
}
