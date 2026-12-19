package dev.oriontech.neoforge.mixin;

import dev.oriontech.neoforge.filter.SlotFilters;
import dev.oriontech.neoforge.filter.SlotRule;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Slot.class)
public abstract class SlotFilterInsertMixin implements SlotFilters.SyncedSlot {
    @Unique private SlotRule orionstech$syncedRule;

    @Override public void orionstech$setSlotRule(SlotRule rule) { orionstech$syncedRule = rule; }
    @Override public SlotRule orionstech$getSlotRule() { return orionstech$syncedRule; }

    // Empty-slot clicks and bundles call safeInsert directly. Reject before it splits the offered stack.
    @Inject(method="safeInsert(Lnet/minecraft/world/item/ItemStack;I)Lnet/minecraft/world/item/ItemStack;",
            at=@At("HEAD"),cancellable=true)
    private void orionstech$filterSafeInsert(ItemStack stack, int amount, CallbackInfoReturnable<ItemStack> result) {
        if (!SlotFilters.allows((Slot)(Object)this, stack)) result.setReturnValue(stack);
    }
}
