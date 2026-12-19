package dev.spacedcore.registry;

import com.mojang.serialization.MapCodec;
import dev.spacedcore.SpacedCore;
import dev.spacedcore.space.generation.MoonBiomeSource;
import dev.spacedcore.space.generation.MarsBiomeSource;
import dev.spacedcore.space.generation.MoonBiomeNoiseDensityFunction;
import dev.spacedcore.space.generation.MoonDensityFunction;
import dev.spacedcore.space.generation.MoonImpactFeature;
import dev.spacedcore.space.generation.MoonNoiseChunkGenerator;
import dev.spacedcore.space.generation.PlanetChunkGenerator;
import dev.spacedcore.worldgen.OreVeinFeature;
import dev.spacedcore.worldgen.OreVeinConfiguration;
import dev.spacedcore.worldgen.SpecifiedOreConfiguration;
import dev.spacedcore.worldgen.SpecifiedOreFeature;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registers SpacedCore world-generation codecs. */
public final class NFWorldgen {
    private static final DeferredRegister<MapCodec<? extends ChunkGenerator>> CHUNK_GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, SpacedCore.MOD_ID);
    private static final DeferredRegister<MapCodec<? extends BiomeSource>> BIOME_SOURCES =
            DeferredRegister.create(Registries.BIOME_SOURCE, SpacedCore.MOD_ID);
    private static final DeferredRegister<Feature<?>> FEATURES =
            DeferredRegister.create(Registries.FEATURE, SpacedCore.MOD_ID);
    private static final DeferredRegister<MapCodec<? extends DensityFunction>> DENSITY_FUNCTION_TYPES =
            DeferredRegister.create(Registries.DENSITY_FUNCTION_TYPE, SpacedCore.MOD_ID);

    public static final DeferredHolder<MapCodec<? extends ChunkGenerator>, MapCodec<? extends ChunkGenerator>> PLANET =
            CHUNK_GENERATORS.register("planet", () -> PlanetChunkGenerator.CODEC);
    public static final DeferredHolder<MapCodec<? extends ChunkGenerator>, MapCodec<? extends ChunkGenerator>> MOON_NOISE =
            CHUNK_GENERATORS.register("moon_noise", () -> MoonNoiseChunkGenerator.CODEC);
    public static final DeferredHolder<MapCodec<? extends BiomeSource>, MapCodec<? extends BiomeSource>> MOON_BIOME_SOURCE =
            BIOME_SOURCES.register("moon", () -> MoonBiomeSource.CODEC);
    public static final DeferredHolder<MapCodec<? extends BiomeSource>, MapCodec<? extends BiomeSource>> MARS_BIOME_SOURCE =
            BIOME_SOURCES.register("mars", () -> MarsBiomeSource.CODEC);
    public static final DeferredHolder<Feature<?>, OreVeinFeature> ORE_VEIN =
            FEATURES.register("ore_vein", () -> new OreVeinFeature(OreVeinConfiguration.CODEC));
    public static final DeferredHolder<Feature<?>, SpecifiedOreFeature> SPECIFIED_ORE =
            FEATURES.register("specified_ore", () -> new SpecifiedOreFeature(SpecifiedOreConfiguration.CODEC));
    public static final DeferredHolder<Feature<?>, MoonImpactFeature> MOON_IMPACTS =
            FEATURES.register("moon_impacts", MoonImpactFeature::new);
    public static final DeferredHolder<MapCodec<? extends DensityFunction>, MapCodec<? extends DensityFunction>> MOON_DENSITY =
            DENSITY_FUNCTION_TYPES.register("moon_density", () -> MoonDensityFunction.CODEC);
    public static final DeferredHolder<MapCodec<? extends DensityFunction>, MapCodec<? extends DensityFunction>> MOON_BIOME_NOISE =
            DENSITY_FUNCTION_TYPES.register("moon_biome_noise", () -> MoonBiomeNoiseDensityFunction.CODEC);

    private NFWorldgen() {
    }

    public static void register(IEventBus modEventBus) {
        CHUNK_GENERATORS.register(modEventBus);
        BIOME_SOURCES.register(modEventBus);
        FEATURES.register(modEventBus);
        DENSITY_FUNCTION_TYPES.register(modEventBus);
    }
}
