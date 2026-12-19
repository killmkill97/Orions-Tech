package dev.spacedcore.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.spacedcore.SpacedCore;
import dev.spacedcore.rocket.RocketEntity;
import dev.spacedcore.space.DynamicPlanetDimensionManager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Applies the rocket's physical tilt to the passenger model without taking over mouse look. */
@EventBusSubscriber(modid = SpacedCore.MOD_ID, value = Dist.CLIENT)
public final class RocketPassengerRenderer {
    private RocketPassengerRenderer() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforePlayerRender(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        if (!(player.getVehicle() instanceof RocketEntity rocket) || !shouldTilt(rocket) || isUpright(rocket)) {
            return;
        }

        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        float pivot = player.getBbHeight() * 0.5F;
        pose.translate(0.0F, pivot, 0.0F);
        Vec3 direction = rocket.renderDirection();
        pose.mulPose(new Quaternionf().rotationTo(
                new Vector3f(0.0F, 1.0F, 0.0F),
                new Vector3f((float) direction.x, (float) direction.y, (float) direction.z)
        ));
        pose.translate(0.0F, -pivot, 0.0F);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterPlayerRender(RenderPlayerEvent.Post event) {
        Player player = event.getEntity();
        if (!(player.getVehicle() instanceof RocketEntity rocket) || !shouldTilt(rocket) || isUpright(rocket)) {
            return;
        }
        event.getPoseStack().popPose();
    }

    private static boolean shouldTilt(RocketEntity rocket) {
        return rocket.level().dimension().equals(DynamicPlanetDimensionManager.spaceTravelDimensionKey())
                || rocket.guidedFlight() && rocket.flying();
    }

    private static boolean isUpright(RocketEntity rocket) {
        return rocket.renderDirection().y >= 0.9999D;
    }
}
