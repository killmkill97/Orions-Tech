package dev.oriontech.neoforge.mixin;

import dev.oriontech.neoforge.registry.TierItemNameColors;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps tier colors in the actual name Component so optional tooltip/color mods can detect them. */
@Mixin(ItemStack.class)
public abstract class TierItemNameColorMixin {
    @Inject(method = "getHoverName", at = @At("RETURN"), cancellable = true)
    private void orionstech$applyVoltageNameColor(CallbackInfoReturnable<Component> callback) {
        ItemStack stack = (ItemStack)(Object)this;
        if (stack.isEmpty() || stack.has(DataComponents.CUSTOM_NAME)) return;

        Integer color = TierItemNameColors.color(stack.getItem());
        if (color == null) return;

        Component name = callback.getReturnValue();
        callback.setReturnValue(name.copy().withStyle(style -> style.withColor(TextColor.fromRgb(color))));
    }
}
