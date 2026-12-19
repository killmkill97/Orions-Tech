package dev.spacedcore.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/** Data-defined ore placement settings for the fixed Overworld, Nether, and Moon deposits. */
public record SpecifiedOreConfiguration(
        List<Target> targets,
        int minY,
        int maxY,
        int minVeinSize,
        int maxVeinSize,
        int attempts,
        Distribution distribution
) implements FeatureConfiguration {
    public static final Codec<SpecifiedOreConfiguration> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Target.CODEC.listOf().fieldOf("targets").forGetter(SpecifiedOreConfiguration::targets),
            Codec.INT.fieldOf("min_y").forGetter(SpecifiedOreConfiguration::minY),
            Codec.INT.fieldOf("max_y").forGetter(SpecifiedOreConfiguration::maxY),
            Codec.INT.fieldOf("min_vein_size").forGetter(SpecifiedOreConfiguration::minVeinSize),
            Codec.INT.fieldOf("max_vein_size").forGetter(SpecifiedOreConfiguration::maxVeinSize),
            Codec.INT.fieldOf("attempts").forGetter(SpecifiedOreConfiguration::attempts),
            Codec.STRING.xmap(Distribution::byId, Distribution::id)
                    .fieldOf("distribution").forGetter(SpecifiedOreConfiguration::distribution)
    ).apply(instance, SpecifiedOreConfiguration::new));

    public SpecifiedOreConfiguration {
        targets = targets == null ? List.of() : List.copyOf(targets);
        distribution = distribution == null ? Distribution.CENTER : distribution;
        if (minY > maxY || minVeinSize < 1 || maxVeinSize < minVeinSize || attempts < 1 || targets.isEmpty()) {
            throw new IllegalArgumentException("Invalid specified ore feature configuration");
        }
    }

    public record Target(ResourceLocation hostTag, BlockState oreState) {
        public static final Codec<Target> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ResourceLocation.CODEC.fieldOf("host_tag").forGetter(Target::hostTag),
                BlockState.CODEC.fieldOf("state").forGetter(Target::oreState)
        ).apply(instance, Target::new));

        public TagKey<Block> tag() {
            return TagKey.create(Registries.BLOCK, this.hostTag);
        }
    }

    public enum Distribution {
        LOWER("lower"),
        CENTER("center"),
        UPPER("upper");

        private final String id;

        Distribution(String id) {
            this.id = id;
        }

        public String id() {
            return this.id;
        }

        public static Distribution byId(String id) {
            for (Distribution distribution : values()) {
                if (distribution.id.equals(id)) {
                    return distribution;
                }
            }
            return CENTER;
        }
    }
}
