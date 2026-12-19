package dev.oriontech.neoforge.mixin;

import dev.oriontech.neoforge.client.SlotFilterClient;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
public abstract class SlotFilterClickMixin {
    // Mouse release, drag and keyboard shortcuts can issue clicks after the ghost edit consumed the press.
    @Inject(method="handleInventoryMouseClick",at=@At("HEAD"),cancellable=true)
    private void orionstech$guardFilterEdit(int menuId, int slot, int button, ClickType type, Player player, CallbackInfo ci) {
        var menu = player.containerMenu;
        if (menu.containerId == menuId && SlotFilterClient.blocksTransfer(menu, slot, type)) ci.cancel();
    }
}
