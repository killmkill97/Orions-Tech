package dev.spacedcore.space.generation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/** Runs the old impact-site shaping from a static lunar configured feature. */
public final class MoonImpactFeature extends Feature<MoonImpactFeature.Configuration> {
    public MoonImpactFeature() {
        super(Configuration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Configuration> context) {
        return MoonImpactSites.carve(
                context.level().getChunk(context.origin().getX() >> 4, context.origin().getZ() >> 4),
                context.level().getSeed(),
                context.config().profile()
        );
    }

    public record Configuration(PlanetGenerationSettings profile) implements FeatureConfiguration {
        public static final Codec<Configuration> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                PlanetGenerationSettings.CODEC.fieldOf("profile").forGetter(Configuration::profile)
        ).apply(instance, Configuration::new));
    }
}
