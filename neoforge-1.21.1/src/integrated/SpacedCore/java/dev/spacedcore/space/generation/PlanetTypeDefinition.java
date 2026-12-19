package dev.spacedcore.space.generation;

import net.minecraft.resources.ResourceLocation;

/** Base terrain shape shared by planets of one type. Per-planet parameters modify these defaults. */
public record PlanetTypeDefinition(
        ResourceLocation id,
        double baseHeight,
        double terrainAmplitude,
        double horizontalScale,
        double roughness,
        double erosion,
        double seaLevel,
        double caveDensity,
        double craterFrequency,
        double volcanism,
        boolean landable
) {
}
