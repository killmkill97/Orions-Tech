package dev.oriontech.neoforge.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.oriontech.neoforge.filter.SlotFilters;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractContainerMenu.class)
public abstract class SlotFilterMenuMixin {
    @WrapOperation(method={"doClick","moveItemStackTo"},at=@At(value="INVOKE",target="Lnet/minecraft/world/inventory/Slot;mayPlace(Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean orionstech$filterInsertion(Slot slot, ItemStack stack, Operation<Boolean> original) {
        return original.call(slot, stack) && SlotFilters.allows(slot, stack);
    }
}
