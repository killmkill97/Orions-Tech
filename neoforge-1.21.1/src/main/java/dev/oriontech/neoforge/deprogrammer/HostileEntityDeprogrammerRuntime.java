package dev.oriontech.neoforge.deprogrammer;

import dev.oriontech.neoforge.registry.ModItems;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** 공격 대상 변경을 막고, 이미 설정된 대상도 서버 틱에서 해제한다. */
public final class HostileEntityDeprogrammerRuntime {
    private HostileEntityDeprogrammerRuntime() {}

    public static void targetChange(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide || mob.getType().is(DeprogrammerTags.SOPHONTS)) return;
        if (!(event.getNewAboutToBeSetTarget() instanceof Player target) || !hasDevice(target)) return;

        // 취소는 기존 타깃을 유지하므로, 보호 대상에게 이미 고정된 경우 먼저 비운다.
        if (mob.getTarget() instanceof Player current && hasDevice(current)) mob.setTarget(null);
        event.setCanceled(true);
    }

    public static void entityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide || mob.getType().is(DeprogrammerTags.SOPHONTS)) return;
        if (mob.getTarget() instanceof Player target && hasDevice(target)) mob.setTarget(null);
    }

    public static boolean hasDevice(Player player) {
        Inventory inventory = player.getInventory();
        return containsDevice(inventory.items) || containsDevice(inventory.armor) || containsDevice(inventory.offhand)
                || CuriosDeprogrammerCompat.isEquipped(player);
    }

    private static boolean containsDevice(Iterable<ItemStack> stacks) {
        for (ItemStack stack : stacks) {
            if (stack.is(ModItems.HOSTILE_ENTITY_DEPROGRAMMER.get())) return true;
        }
        return false;
    }
}
