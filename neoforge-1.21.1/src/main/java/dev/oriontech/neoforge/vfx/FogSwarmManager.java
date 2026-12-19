package dev.oriontech.neoforge.vfx;

import dev.oriontech.neoforge.suspensor.SuspensorMovement;
import dev.oriontech.neoforge.suspensor.SuspensorStepAssist;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** 로컬 플레이어의 스웜을 만들고, 매 틱 상태를 갱신한다. */
@EventBusSubscriber(modid = "orionstech", value = Dist.CLIENT)
public final class FogSwarmManager {
    private static FogSwarm swarm;
    private static LocalPlayer owner;
    private static FogModeResolver.StepInfo step;

    private FogSwarmManager() {}

    private static void clear() {
        if (swarm != null) swarm.release();
        swarm = null;
        owner = null;
        step = null;
    }

    public static void stepped(LocalPlayer player, Vec3 start) {
        if (player != Minecraft.getInstance().player || !FogConfig.ENABLED.get()
                || !SuspensorMovement.active(player) || player.getAbilities().flying) return;
        var attribute = player.getAttribute(Attributes.STEP_HEIGHT);
        if (attribute == null || !attribute.hasModifier(SuspensorStepAssist.ID)) return;
        Vec3 delta = player.position().subtract(start);
        if (delta.horizontalDistanceSqr() < 1.0E-8 || delta.y > player.maxUpStep() + 1.0E-5) return;

        // 다른 장비의 단차 보정까지 포함해 서스펜서 없이도 오를 수 있는 높이는 제외한다.
        var normal = new AttributeInstance(Attributes.STEP_HEIGHT, ignored -> {});
        normal.replaceFrom(attribute);
        normal.removeModifier(SuspensorStepAssist.ID);
        if (delta.y <= normal.getValue() + 1.0E-5) return;
        if (owner != player) clear();
        owner = player;
        Vec3 direction = new Vec3(delta.x, 0, delta.z).normalize();
        step = new FogModeResolver.StepInfo(start, direction, delta.y, player.tickCount);
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof LocalPlayer player) || player != Minecraft.getInstance().player) return;
        if (owner != null && owner != player) clear();

        if (step != null && player.tickCount - step.tick() >= FogModeResolver.StepInfo.LIFETIME) step = null;
        var resolved = FogConfig.ENABLED.get() ? FogModeResolver.resolve(player, step) : null;
        if (resolved == null) {
            clear();
            return;
        }
        if (swarm == null) {
            owner = player;
            swarm = new FogSwarm();
        }
        if (resolved.mode() != FogMode.STEP) step = null;
        swarm.update(player, resolved);
    }
}
