package dev.spacedcore.client;

import dev.spacedcore.SpacedCore;
import dev.spacedcore.space.DynamicPlanetDimensionManager;
import dev.spacedcore.space.generation.MarsBiomeSource;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Applies the Mars visual effect to already-open and older saved dimensions. */
@EventBusSubscriber(modid = SpacedCore.MOD_ID, value = Dist.CLIENT)
public final class MarsClientEvents {
    private static final ResourceKey<Biome> FROZEN_LAND = ResourceKey.create(
            Registries.BIOME, ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "frozen_land"));

    private MarsClientEvents() {
    }

    @SubscribeEvent
    public static void applyMarsEffects(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        MarsEffects.applyToMars(minecraft.level);
        if (minecraft.level == null || minecraft.player == null
                || !minecraft.level.dimension().equals(DynamicPlanetDimensionManager.marsDimensionKey())
                || !minecraft.level.getBiome(minecraft.player.blockPosition()).is(FROZEN_LAND)
                || !minecraft.level.canSeeSky(minecraft.player.blockPosition())) {
            return;
        }

        for (int i = 0; i < 4; i++) {
            double x = minecraft.player.getX() + minecraft.level.random.nextDouble() * 18.0D - 9.0D;
            double y = minecraft.player.getY() + 4.0D + minecraft.level.random.nextDouble() * 8.0D;
            double z = minecraft.player.getZ() + minecraft.level.random.nextDouble() * 18.0D - 9.0D;
            if (MarsBiomeSource.regionAt(MarsBiomeSource.DEFAULT_BIOME_NOISE_SEED,
                    (int) Math.floor(x), (int) Math.floor(z)) == MarsBiomeSource.Region.FROZEN_LAND) {
                minecraft.level.addParticle(ParticleTypes.SNOWFLAKE, x, y, z,
                        minecraft.level.random.nextDouble() * 0.02D - 0.01D,
                        -0.06D, minecraft.level.random.nextDouble() * 0.02D - 0.01D);
            }
        }
    }
}
