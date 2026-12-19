package dev.oriontech.neoforge.client;

import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;

/** Client sky and lighting presentation for the fixed, sunless Void Bubble dimension. */
@EventBusSubscriber(modid = "orionstech", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class VoidBubbleClient {
    @SubscribeEvent
    public static void registerDimensionEffects(RegisterDimensionSpecialEffectsEvent event) {
        event.register(ResourceLocation.parse("orionstech:void_bubbles"),
                new DimensionSpecialEffects(Float.NaN, true, DimensionSpecialEffects.SkyType.NONE, true, true) {
                    @Override
                    public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
                        return Vec3.ZERO;
                    }

                    @Override
                    public boolean isFoggyAt(int x, int z) {
                        return false;
                    }
                });
    }

    private VoidBubbleClient() {}
}
