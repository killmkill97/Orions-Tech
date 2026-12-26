package dev.spacedcore.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.spacedcore.client.OrbitSkyRenderer.StationFrame;
import dev.spacedcore.rocket.RocketEntity;
import dev.spacedcore.space.OrbitDimensions;
import dev.spacedcore.space.PlanetModel;
import dev.spacedcore.space.PlanetaryTravelRoute;
import dev.spacedcore.space.SolarSystemCatalog;
import dev.spacedcore.space.SpaceTravelTrajectory;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Project the solar catalog from a moving observer without placing astronomical coordinates in the level. */
public final class SpaceTravelSkyRenderer {
    private static final Vec3 LOW_ORBIT = new Vec3(0, 0.72, -0.694).normalize()
            .scale(PlanetModel.EARTH.radius + 400_000);
    private static final PlanetaryTravelRoute LEGACY = PlanetaryTravelRoute.legacyEarthToMoon();

    private SpaceTravelSkyRenderer() {}

    public static void render(ClientLevel level, float partialTick, Matrix4f view, Matrix4f projection) {
        var mc = Minecraft.getInstance();
        var camera = mc.gameRenderer.getMainCamera();
        RocketEntity rocket = camera.getEntity() != null && camera.getEntity().getVehicle() instanceof RocketEntity r ? r : null;
        double seconds = ((double)level.getGameTime() + partialTick) / 20.0;
        var station = stationFrame(rocket, seconds, partialTick);
        if (station != null) view = station.view(view);
        // A dimension change may deliver the rider before the vehicle and its route.
        // Keep the star field until synchronization instead of flashing an unrelated Earth.
        boolean waiting = rocket == null ? mc.player != null && mc.player.tickCount < 40
                : rocket.spaceTravelRoute().isEmpty() && rocket.flightId() != null;
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try (var renderer = new PlanetRenderer(view, projection, seconds)) {
            renderer.background();
            if (waiting) return;
            var scene = scene(rocket, seconds, partialTick, station);
            if (scene.target != null) SpaceTravelHud.track(view, projection, scene.target.relative, scene.target.radius);
            for (var body : scene.bodies) {
                renderer.draw(body.model, body.relative, body.radius, body.light, body.color, 1, body.marker);
            }
        } finally {
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
        }
    }

    record Body(PlanetModel model, Vec3 relative, double radius, Vec3 light, int color, boolean marker) {}

    private static StationFrame stationFrame(RocketEntity rocket, double seconds, float partialTick) {
        if (rocket == null || !rocket.orbitalFlight()) return null;
        var route = rocket.spaceTravelRoute().orElse(null);
        if (route == null || route.isSurfaceTransfer()) return null;
        double t = rocket.spaceTravelProgress(partialTick);
        boolean arriving = t > 0.5;
        double offset = arriving ? t - 1 : t;
        int duration = rocket.spaceTravelDurationTicks();
        // Limit the rotating reference frame to part of one station orbit even on long routes.
        double span = Math.min(SpaceTravelTrajectory.planetSpan(duration), 600.0 / duration);
        return OrbitSkyRenderer.handoff(arriving ? route.destination() : route.origin(),
                seconds, Math.abs(offset) / span, offset * duration);
    }

    private record Scene(List<Body> bodies, Body target) {}

    private static Scene scene(RocketEntity rocket, double seconds, float partialTick, StationFrame station) {
        var route = rocket == null ? null : rocket.spaceTravelRoute().orElse(LEGACY);
        var flight = route == null ? null : SpaceTravelTrajectory.flight(route, seconds,
                rocket.spaceTravelProgress(partialTick), rocket.hasCreativeEngine(), rocket.spaceTravelDurationTicks());
        var earth = SpaceTravelTrajectory.SOLAR.planets().get(SolarSystemCatalog.EARTH_INDEX);
        Vec3 observer = flight == null
                ? SpaceTravelTrajectory.orbitMetres(earth.orbitalDistanceAu(), earth.orbitalSpeedKmPerSecond(),
                        earth.orbitalPhaseRadians(), seconds).add(LOW_ORBIT)
                : flight.observer();
        if (station != null && flight != null) {
            Vec3 center = rocket.spaceTravelProgress(partialTick) > 0.5 ? flight.destination() : flight.origin();
            observer = center.add(station.toSpace(observer.subtract(center)));
        }
        List<Body> scene = new ArrayList<>();
        scene.add(new Body(PlanetModel.SUN, observer.scale(-1), PlanetModel.SUN.radius, Vec3.ZERO, 0xFFF4DB, true));
        var origin = route == null ? null : PlanetModel.forBody(route.origin());
        var destination = route == null ? null : PlanetModel.forBody(route.destination());
        var startBody = route == null ? null : OrbitDimensions.solar(route.origin().dimension());
        var endBody = route == null ? null : OrbitDimensions.solar(route.destination().dimension());
        Body target = null;
        if (flight != null) {
            Body start = add(scene, origin, flight.origin(), observer, route.origin().radiusEarths(), route.origin().mapColor(), true);
            target = route.isSurfaceTransfer() ? start
                    : add(scene, destination, flight.destination(), observer, route.destination().radiusEarths(), route.destination().mapColor(), true);
        }
        for (var planet : SpaceTravelTrajectory.SOLAR.planets()) {
            PlanetModel model = PlanetModel.named(planet.name());
            if (model == PlanetModel.OTHER) continue;
            Vec3 position = SpaceTravelTrajectory.orbitMetres(planet.orbitalDistanceAu(), planet.orbitalSpeedKmPerSecond(),
                    planet.orbitalPhaseRadians(), seconds);
            if (model != origin && model != destination) {
                add(scene, model, position, observer, planet.radiusEarths(), planet.mapColor(), true);
            }
            for (var moon : planet.moons()) {
                var satellite = PlanetModel.named(moon.name());
                if ((startBody != null && moon.equals(startBody.moon()))
                        || (endBody != null && moon.equals(endBody.moon()))) continue;
                var centre = position.add(SpaceTravelTrajectory.orbitMetres(moon.orbitalDistanceAu(),
                        moon.orbitalSpeedKmPerSecond(), moon.orbitalPhaseRadians(), seconds));
                add(scene, satellite, centre, observer, moon.radiusEarths(), moon.mapColor(), satellite == PlanetModel.MOON);
            }
        }
        scene.sort(Comparator.comparingDouble((Body b) -> b.relative.lengthSqr()).reversed());
        return new Scene(scene, target);
    }

    private static Body add(List<Body> scene, PlanetModel model, Vec3 centre, Vec3 observer,
                            double earthRadii, int color, boolean marker) {
        Body body = new Body(model, centre.subtract(observer), model.radiusOr(earthRadii),
                centre.normalize().scale(-1), color, marker);
        scene.add(body);
        return body;
    }
}
