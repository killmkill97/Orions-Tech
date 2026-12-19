package dev.spacedcore.space.generation;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/** Static Moon noise-settings bridge for the existing crater and noodle-cave field. */
public record MoonDensityFunction(PlanetGenerationSettings profile, boolean includeCaves)
        implements DensityFunction.SimpleFunction {
    public static final MapCodec<MoonDensityFunction> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            PlanetGenerationSettings.CODEC.fieldOf("profile").forGetter(MoonDensityFunction::profile),
            com.mojang.serialization.Codec.BOOL.fieldOf("include_caves").forGetter(MoonDensityFunction::includeCaves)
    ).apply(instance, MoonDensityFunction::new));
    private static final KeyDispatchDataCodec<MoonDensityFunction> KEY_CODEC = KeyDispatchDataCodec.of(CODEC);

    @Override
    public double compute(FunctionContext context) {
        int x = context.blockX();
        int y = context.blockY();
        int z = context.blockZ();
        int surface = PlanetTerrainSampler.terrainHeight(this.profile, x, z);
        if (this.includeCaves && PlanetTerrainSampler.isCave(this.profile, true, x, y, z, surface, -64)) {
            return -1.0D;
        }
        // The initial field is sampled at 0.390625 by Minecraft's surface estimator.
        return (surface - y) * 0.08D + (this.includeCaves ? 0.0D : 0.390625D);
    }

    @Override
    public double minValue() {
        return -64.0D;
    }

    @Override
    public double maxValue() {
        return 64.0D;
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return KEY_CODEC;
    }
}
