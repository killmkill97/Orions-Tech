package dev.spacedcore.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

public record OreVeinConfiguration(OreHost host) implements FeatureConfiguration {
    public static final Codec<OreVeinConfiguration> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.xmap(OreHost::byId, OreHost::id)
                    .fieldOf("host")
                    .forGetter(OreVeinConfiguration::host)
    ).apply(instance, OreVeinConfiguration::new));

    public OreVeinConfiguration {
        host = host == null ? OreHost.STONE : host;
    }
}
