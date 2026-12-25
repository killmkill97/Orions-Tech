package dev.oriontech.neoforge.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.oriontech.neoforge.client.SlotFilterClient;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(MultiPlayerGameMode.class)
public abstract class SlotFilterClickMixin {
    // Mouse release, drag and keyboard shortcuts can issue clicks after the ghost edit consumed the press.
    @WrapMethod(method="handleInventoryMouseClick")
    private void orionstech$guardFilterEdit(int menuId, int slot, int button, ClickType type, Player player, Operation<Void> original) {
        var menu = player.containerMenu;
        if (menu.containerId == menuId) {
            type = SlotFilterClient.filterClick(menu, player.getInventory(), slot, button, type);
            if (type == null) return;
        }
        original.call(menuId, slot, button, type, player);
    }
}
