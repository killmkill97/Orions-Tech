package dev.oriontech.neoforge.vfx;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(BuiltInRegistries.PARTICLE_TYPE, "orionstech");

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FOG_DOT =
            PARTICLES.register("fog_dot", () -> new SimpleParticleType(false));

    private ModParticles() {}
}
