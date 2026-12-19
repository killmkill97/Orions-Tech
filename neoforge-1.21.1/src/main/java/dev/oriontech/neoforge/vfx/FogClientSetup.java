package dev.oriontech.neoforge.vfx;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/** 모드 버스: 파티클 공급자 등록. */
@EventBusSubscriber(modid = "orionstech", value = Dist.CLIENT)
public final class FogClientSetup {
    private FogClientSetup() {}

    @SubscribeEvent
    public static void providers(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.FOG_DOT.get(), FogDotParticle.Provider::new);
    }
}
