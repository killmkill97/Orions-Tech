package dev.spacedcore.worldgen;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

/** Places compact connected ore clusters with data-controlled size and vertical distribution. */
public final class SpecifiedOreFeature extends Feature<SpecifiedOreConfiguration> {
    private static final int[][] DIRECTIONS = {
            {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}
    };

    public SpecifiedOreFeature(Codec<SpecifiedOreConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<SpecifiedOreConfiguration> context) {
        SpecifiedOreConfiguration config = context.config();
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = context.origin();
        int chunkMinX = origin.getX() & ~15;
        int chunkMinZ = origin.getZ() & ~15;
        boolean placedAny = false;

        for (int attempt = 0; attempt < config.attempts(); attempt++) {
            int x = chunkMinX + random.nextInt(16);
            int z = chunkMinZ + random.nextInt(16);
            int y = sampleY(random, config);
            int size = config.minVeinSize() + random.nextInt(config.maxVeinSize() - config.minVeinSize() + 1);
            List<BlockPos> vein = new ArrayList<>(size);
            BlockPos center = new BlockPos(x, y, z);
            if (matchingTarget(level.getBlockState(center), config.targets()) != null) {
                vein.add(center);
            }

            for (int tries = 0; vein.size() < size && tries < size * 16; tries++) {
                if (vein.isEmpty()) {
                    int retryX = chunkMinX + random.nextInt(16);
                    int retryZ = chunkMinZ + random.nextInt(16);
                    int retryY = sampleY(random, config);
                    BlockPos retry = new BlockPos(retryX, retryY, retryZ);
                    if (matchingTarget(level.getBlockState(retry), config.targets()) != null) {
                        vein.add(retry);
                    }
                    continue;
                }

                BlockPos parent = vein.get(random.nextInt(vein.size()));
                int[] direction = DIRECTIONS[random.nextInt(DIRECTIONS.length)];
                BlockPos candidate = parent.offset(direction[0], direction[1], direction[2]);
                if (candidate.getY() < config.minY() || candidate.getY() > config.maxY()
                        || candidate.getY() < level.getMinBuildHeight() || candidate.getY() >= level.getMaxBuildHeight()
                        || vein.contains(candidate)
                        || matchingTarget(level.getBlockState(candidate), config.targets()) == null) {
                    continue;
                }
                vein.add(candidate);
            }

            for (BlockPos pos : vein) {
                BlockState host = level.getBlockState(pos);
                SpecifiedOreConfiguration.Target target = matchingTarget(host, config.targets());
                if (target != null && level.setBlock(pos, target.oreState(), 2)) {
                    placedAny = true;
                }
            }
        }
        return placedAny;
    }

    private static int sampleY(RandomSource random, SpecifiedOreConfiguration config) {
        double fraction = switch (config.distribution()) {
            case LOWER -> {
                double value = random.nextDouble();
                yield value * value;
            }
            case UPPER -> {
                double value = random.nextDouble();
                yield 1.0D - value * value;
            }
            case CENTER -> (random.nextDouble() + random.nextDouble()) * 0.5D;
        };
        return config.minY() + (int) Math.round(fraction * (config.maxY() - config.minY()));
    }

    private static SpecifiedOreConfiguration.Target matchingTarget(
            BlockState state,
            List<SpecifiedOreConfiguration.Target> targets
    ) {
        for (SpecifiedOreConfiguration.Target target : targets) {
            if (state.is(target.tag())) {
                return target;
            }
        }
        return null;
    }
}
