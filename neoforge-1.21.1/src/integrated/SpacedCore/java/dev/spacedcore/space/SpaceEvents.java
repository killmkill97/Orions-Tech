package dev.spacedcore.space;

import dev.spacedcore.SpacedCore;
import dev.spacedcore.menu.ObservatoryMenu;
import dev.spacedcore.network.OrbitSkyPayload;
import dev.spacedcore.network.SpaceNetwork;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Initializes space data and restores only dynamic levels occupied by saved players. */
@EventBusSubscriber(modid = SpacedCore.MOD_ID)
public final class SpaceEvents {
    /**
     * A total multiplier of -5/6 turns vanilla's 0.08 gravity into 0.013333...
     * while still respecting any other gravity modifiers supplied by another mod.
     */
    public static final double MOON_GRAVITY_MULTIPLIER = 1.0D / 6.0D;
    /** Mars surface gravity is about 3.71/9.81 = 0.378 of Earth's. */
    public static final double MARS_GRAVITY_MULTIPLIER = 0.38D;
    private static final float MOON_SAFE_FALL_DISTANCE = 18.0F;
    private static final float MARS_SAFE_FALL_DISTANCE = 8.0F;
    private static final float VANILLA_SAFE_FALL_DISTANCE = 3.0F;
    private static final ResourceLocation MOON_GRAVITY_MODIFIER_ID =
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "moon_gravity");
    private static final AttributeModifier MOON_GRAVITY_MODIFIER = new AttributeModifier(
            MOON_GRAVITY_MODIFIER_ID,
            MOON_GRAVITY_MULTIPLIER - 1.0D,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
    );
    private static final ResourceLocation MARS_GRAVITY_MODIFIER_ID =
            ResourceLocation.fromNamespaceAndPath(SpacedCore.MOD_ID, "mars_gravity");
    private static final AttributeModifier MARS_GRAVITY_MODIFIER = new AttributeModifier(
            MARS_GRAVITY_MODIFIER_ID,
            MARS_GRAVITY_MULTIPLIER - 1.0D,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
    );

    private SpaceEvents() {
    }

    public static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
            DynamicPlanetDimensionManager.ensureSpaceTravelLevel(level.getServer());
            SpaceSavedData space = SpaceSavedData.get(level);
            DynamicPlanetDimensionManager.restorePlayerOccupiedLevels(level.getServer(), space);
        }
    }

    /** Ensures older saves also attach the statically-defined Moon level after world baking. */
    public static void onServerStarted(ServerStartedEvent event) {
        AsteroidConfig.load();
        DynamicPlanetDimensionManager.ensureMoonLevel(event.getServer());
    }

    /**
     * Applies planetary gravity before an entity tick, so movement on the first
     * tick after a dimension change already uses the destination gravity.
     * This event also fires on the logical client; applying the same transient
     * modifier there keeps local prediction smooth while the server attribute
     * synchronization catches up.
     */
    public static void onEntityTick(EntityTickEvent.Pre event) {
        if (event.getEntity() instanceof LivingEntity living) {
            updatePlanetGravity(living);
            if (!living.level().isClientSide && living instanceof Player player) {
                SpaceSuitSystem.tick(player);
                if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                    if (player.tickCount % OxygenSystem.TICKS_PER_SATURATION_USE == 0) {
                        SpaceNetwork.sendSpaceSuitStatus(serverPlayer, SpaceSuitSystem.status(player));
                    }
                }
                SpaceBaseEnvironment.handleVacuumDamage(player);
            }
        }
    }

    /** Scales safe-fall distance for the Moon and Mars while preserving excess damage. */
    public static void onLivingFall(LivingFallEvent event) {
        LivingEntity living = event.getEntity();
        float safeFallDistance;
        if (living.level().dimension().equals(DynamicPlanetDimensionManager.moonDimensionKey())) {
            safeFallDistance = MOON_SAFE_FALL_DISTANCE;
        } else if (living.level().dimension().equals(DynamicPlanetDimensionManager.marsDimensionKey())) {
            safeFallDistance = MARS_SAFE_FALL_DISTANCE;
        } else {
            return;
        }
        event.setDistance(Math.max(0.0F, event.getDistance()
                - (safeFallDistance - VANILLA_SAFE_FALL_DISTANCE)));
    }

    /** Updates lunar or Martian gravity, removing these modifiers elsewhere. */
    public static void updatePlanetGravity(LivingEntity living) {
        AttributeInstance gravity = living.getAttribute(Attributes.GRAVITY);
        if (gravity == null) {
            return;
        }

        if (living.level().dimension().equals(DynamicPlanetDimensionManager.moonDimensionKey())) {
            gravity.addOrUpdateTransientModifier(MOON_GRAVITY_MODIFIER);
        } else {
            gravity.removeModifier(MOON_GRAVITY_MODIFIER_ID);
        }
        if (living.level().dimension().equals(DynamicPlanetDimensionManager.marsDimensionKey())) {
            gravity.addOrUpdateTransientModifier(MARS_GRAVITY_MODIFIER);
        } else {
            gravity.removeModifier(MARS_GRAVITY_MODIFIER_ID);
        }
    }

    @SubscribeEvent
    public static void enterOrbit(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) OrbitSkyPayload.sync(player);
    }

    @SubscribeEvent
    public static void joinOrbit(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            OrbitSkyPayload.sync(player);
            dev.spacedcore.network.AsteroidTablePayload.send(player);
        }
    }

    private static void checkOrbitFall(ServerPlayer player) {
        var level = player.serverLevel();
        if (!OrbitDimensions.isOrbit(level.dimension()) || player.getY() >= level.getMinBuildHeight() - 8
                || !player.isAlive() || player.isPassenger() || player.isChangingDimension()
                || player.isSpectator() || player.isNoGravity() || player.getAbilities().flying) return;
        var surface = OrbitDimensions.nearestSurface(level.getServer(), level.dimension());
        var target = surface.getWorldBorder().clampToBounds(player.position());
        if (player.teleportTo(surface, target.getX() + 0.5, surface.getMaxBuildHeight() + 32, target.getZ() + 0.5,
                Set.of(), player.getYRot(), player.getXRot())) {
            player.resetFallDistance();
        }
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        for (var player : event.getServer().getPlayerList().getPlayers()) checkOrbitFall(player);
        ServerLevel travelLevel = event.getServer().getLevel(DynamicPlanetDimensionManager.spaceTravelDimensionKey());
        if (travelLevel != null) {
            SpaceTravelCelestialManager.tick(travelLevel);
        }
        ServerLevel overworld = event.getServer().overworld();
        if (overworld != null) {
            SpaceSavedData space = SpaceSavedData.get(overworld);
            space.tickIndustry();
            if (event.getServer().getTickCount() % 20 == 0) {
                space.tickSatelliteData();
            }
            // Keep moving cargo and its phase smooth for players currently watching a starmap.
            if (event.getServer().getTickCount() % 5 == 0) {
                event.getServer().getPlayerList().getPlayers().stream()
                        .filter(player -> player.containerMenu instanceof ObservatoryMenu)
                        .forEach(player -> SpaceNetwork.sendCatalog(player, space));
            }
        }
    }
}
