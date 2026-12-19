package dev.spacedcore.worldgen;

import dev.spacedcore.material.NFMaterial;
import dev.spacedcore.registry.NFContent;
import dev.spacedcore.space.generation.PlanetGenerationSettings;
import dev.spacedcore.space.generation.PlanetTerrainSampler;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

public final class OreVeinGenerator {
    private static final ResourceLocation BALANCED_PROFILE =
            ResourceLocation.fromNamespaceAndPath("orionstech", "balanced");

    private OreVeinGenerator() {
    }

    public static int place(WorldGenLevel level, RandomSource random, BlockPos origin, OreHost host) {
        OreVeinDefinition definition = OreVeinCatalog.select(random, BALANCED_PROFILE).orElse(null);
        if (definition == null) {
            return 0;
        }
        List<NFMaterial> materials = OreVeinCatalog.supportedMaterials(definition);
        if (materials.isEmpty()) {
            return 0;
        }

        int radiusX = 8 + random.nextInt(5);
        int radiusY = 2 + random.nextInt(3);
        int radiusZ = 8 + random.nextInt(5);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int placed = 0;
        for (int x = -radiusX; x <= radiusX; x++) {
            double nx = (double) x / radiusX;
            for (int z = -radiusZ; z <= radiusZ; z++) {
                double nz = (double) z / radiusZ;
                for (int y = -radiusY; y <= radiusY; y++) {
                    double ny = (double) y / radiusY;
                    if (nx * nx + ny * ny + nz * nz > 1.0D || random.nextFloat() > 0.82F) {
                        continue;
                    }
                    cursor.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                    if (!canReplace(level.getBlockState(cursor), host)) {
                        continue;
                    }
                    BlockState ore = oreState(materials.get(random.nextInt(materials.size())), host);
                    if (ore != null && level.setBlock(cursor, ore, 2)) {
                        placed++;
                    }
                }
            }
        }
        return placed;
    }

    public static void generatePlanetChunk(
            ChunkAccess chunk,
            PlanetGenerationSettings profile,
            Map<String, Integer> placementShares,
            int minimumY,
            int maximumY
    ) {
        long chunkSalt = chunk.getPos().toLong() * 0x9E3779B97F4A7C15L;
        RandomSource random = RandomSource.create(profile.seed() ^ chunkSalt ^ 0x4F52455F5645494EL);
        if (random.nextInt(4) != 0) {
            return;
        }
        OreVeinDefinition definition = placementShares.isEmpty()
                ? OreVeinCatalog.select(random, profile.oreProfile()).orElse(null)
                : OreVeinCatalog.select(random, placementShares).orElse(null);
        if (definition == null) {
            return;
        }
        List<NFMaterial> materials = OreVeinCatalog.supportedMaterials(definition);
        if (materials.isEmpty()) {
            return;
        }

        int worldCenterX = chunk.getPos().getMinBlockX() + 8;
        int worldCenterZ = chunk.getPos().getMinBlockZ() + 8;
        int terrainHeight = Math.min(maximumY, PlanetTerrainSampler.terrainHeight(profile, worldCenterX, worldCenterZ));
        int lowerY = minimumY + 8;
        int upperY = terrainHeight - 5;
        if (upperY <= lowerY) {
            return;
        }
        int centerY = lowerY + random.nextInt(upperY - lowerY + 1);
        int centerX = 6 + random.nextInt(5);
        int centerZ = 6 + random.nextInt(5);
        int radiusX = 5 + random.nextInt(3);
        int radiusY = 2 + random.nextInt(3);
        int radiusZ = 5 + random.nextInt(3);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        BlockState regolith = NFContent.PLANETARY_REGOLITH.get().defaultBlockState();

        for (int localX = Math.max(0, centerX - radiusX); localX <= Math.min(15, centerX + radiusX); localX++) {
            double nx = (double) (localX - centerX) / radiusX;
            for (int localZ = Math.max(0, centerZ - radiusZ); localZ <= Math.min(15, centerZ + radiusZ); localZ++) {
                double nz = (double) (localZ - centerZ) / radiusZ;
                for (int y = centerY - radiusY; y <= centerY + radiusY; y++) {
                    double ny = (double) (y - centerY) / radiusY;
                    if (nx * nx + ny * ny + nz * nz > 1.0D || random.nextFloat() > 0.82F) {
                        continue;
                    }
                    cursor.set(localX, y, localZ);
                    if (!chunk.getBlockState(cursor).is(regolith.getBlock())) {
                        continue;
                    }
                    BlockState ore = oreState(materials.get(random.nextInt(materials.size())), OreHost.REGOLITH);
                    if (ore != null) {
                        chunk.setBlockState(cursor, ore, false);
                    }
                }
            }
        }
    }

    private static boolean canReplace(BlockState state, OreHost host) {
        return switch (host) {
            case STONE -> state.is(Blocks.STONE);
            case NETHER -> state.is(Blocks.NETHERRACK);
            case END -> state.is(Blocks.END_STONE);
            case REGOLITH -> state.is(NFContent.PLANETARY_REGOLITH.get());
        };
    }

    private static BlockState oreState(NFMaterial material, OreHost host) {
        return NFContent.oreBlock(material, host)
                .map(holder -> holder.get().defaultBlockState())
                .orElse(null);
    }
}
