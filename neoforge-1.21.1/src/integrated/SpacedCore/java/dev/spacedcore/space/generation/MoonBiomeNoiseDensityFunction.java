package dev.spacedcore.space.generation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/** Exposes the Moon's continuous biome selection field through the static noise router. */
public record MoonBiomeNoiseDensityFunction(long seed) implements DensityFunction.SimpleFunction {
    public static final MapCodec<MoonBiomeNoiseDensityFunction> CODEC = Codec.LONG
            .fieldOf("seed")
            .xmap(MoonBiomeNoiseDensityFunction::new, MoonBiomeNoiseDensityFunction::seed);
    private static final KeyDispatchDataCodec<MoonBiomeNoiseDensityFunction> KEY_CODEC = KeyDispatchDataCodec.of(CODEC);

    @Override
    public double compute(FunctionContext context) {
        // Climate.Sampler already converts biome quart coordinates back to
        // block coordinates before evaluating its density functions.
        return MoonBiomeSource.sampleBiomeSelectionNoise(this.seed, context.blockX(), context.blockZ());
    }

    @Override
    public double minValue() {
        return -2.0D;
    }

    @Override
    public double maxValue() {
        return 1.0D;
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return KEY_CODEC;
    }
}
