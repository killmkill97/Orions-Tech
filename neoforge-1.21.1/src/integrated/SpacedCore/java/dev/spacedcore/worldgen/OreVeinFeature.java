package dev.spacedcore.worldgen;

import com.mojang.serialization.Codec;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

/** Places one broad, flattened cluster selected from the shared ore vein catalog. */
public final class OreVeinFeature extends Feature<OreVeinConfiguration> {
    public OreVeinFeature(Codec<OreVeinConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<OreVeinConfiguration> context) {
        return OreVeinGenerator.place(
                context.level(),
                context.random(),
                context.origin(),
                context.config().host()
        ) > 0;
    }
}
