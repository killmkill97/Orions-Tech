package dev.oriontech.neoforge.menu;

import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** 상자와 같은 NeoForge 기본 상호작용 규칙을 모든 기계 GUI에 적용한다. */
public final class MachineInteractionRules {
    private MachineInteractionRules() {}

    public static boolean canOpenGui(PlayerInteractEvent.RightClickBlock event) {
        var player = event.getEntity();
        if (!player.isSecondaryUseActive()) return true;
        var main = player.getMainHandItem();
        var off = player.getOffhandItem();
        if (main.isEmpty() && off.isEmpty()) return true;
        // 양손의 doesSneakBypassUse도 상자와 동일하게 존중한다.
        // 기본 아이템은 웅크려 사용할 때 블록 GUI 대신 자신의 useOn/use 경로로 넘어간다.
        return main.doesSneakBypassUse(event.getLevel(), event.getPos(), player)
                && off.doesSneakBypassUse(event.getLevel(), event.getPos(), player);
    }
}
