package dev.spacedcore.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.spacedcore.SpacedCore;
import dev.spacedcore.rocket.RocketEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/** Applies the rocket's physical tilt to the passenger model without taking over mouse look. */
@EventBusSubscriber(modid = SpacedCore.MOD_ID, value = Dist.CLIENT)
public final class RocketPassengerRenderer {
    private RocketPassengerRenderer() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforePlayerRender(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        if (!(player.getVehicle() instanceof RocketEntity rocket)) return;

        float partial = event.getPartialTick();
        var rotation = rocket.renderRotation(partial);
        Vec3 offset = rocket.renderSeatOffset(player, partial, rotation);
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(offset.x, offset.y, offset.z);
        pose.mulPose(rotation);
        // The seated model's thighs rest 10 model pixels above its origin before player scaling.
        // Place them on the one-pixel seat in the ship's frame, without changing mouse look.
        pose.translate(0, 1.0 / 16 - 10.0 / 16 * 0.9375 * player.getScale(), 0);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterPlayerRender(RenderPlayerEvent.Post event) {
        if (event.getEntity().getVehicle() instanceof RocketEntity) event.getPoseStack().popPose();
    }
}
