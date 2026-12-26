package dev.spacedcore.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.spacedcore.SpacedCore;
import dev.spacedcore.rocket.RocketEntity;
import dev.spacedcore.space.OrbitDimensions;
import dev.spacedcore.space.OrbitDimensions.Anchor;
import dev.spacedcore.space.PlanetModel;
import dev.spacedcore.space.PlanetaryTravelRoute.Body;
import dev.spacedcore.space.SpaceTravelTrajectory;
import dev.spacedcore.space.StarSystemSnapshot;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.joml.Matrix4f;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;

/** The station's local up vector always points away from the body, while the sky moves past it. */
@EventBusSubscriber(modid = SpacedCore.MOD_ID, value = Dist.CLIENT)
public final class OrbitSkyRenderer {
    private static final double STATION_PERIOD_SECONDS = 5 * 60;
    private static final double STATION_RADIANS_PER_SECOND = Math.TAU / STATION_PERIOD_SECONDS;
    private static StarSystemSnapshot remote;
    private static Sky sky;

    private OrbitSkyRenderer() {}

    static double stationPhase(double seconds) {
        return (seconds % STATION_PERIOD_SECONDS) * STATION_RADIANS_PER_SECOND;
    }

    public static void setRemoteSystem(StarSystemSnapshot system) {
        remote = system;
        sky = null;
    }

    @SubscribeEvent
    public static void disconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        setRemoteSystem(null);
    }

    /** The sky and the observer must use opposite transforms of the same orbital frame. */
    static final class StationFrame {
        private final Quaterniond toStation;

        private StationFrame(PlanetModel model, double angle, double blend) {
            // Match local() in planet.fsh, then map the equator to the station's YZ orbit.
            // Local +Y is radial, +Z is along the track and -X points along the spin axis.
            // JOML 1.10.5's Quaterniond.rotationX puts the cosine in z instead of w.
            toStation = new Quaterniond().rotateX(-angle * blend)
                    .rotateZ((Math.PI / 2 - model.tilt) * blend);
            if (model == PlanetModel.SATURN) toStation.rotateY(-Math.atan2(0.8, 0.6) * blend);
        }

        static StationFrame at(PlanetModel model, double seconds) {
            return new StationFrame(model, stationPhase(seconds), 1);
        }

        Matrix4f view(Matrix4f camera) {
            return new Matrix4f(camera).rotate(toStation.get(new Quaternionf()));
        }

        Vec3 toSpace(Vec3 offset) {
            var v = toStation.transformInverse(offset.x, offset.y, offset.z, new Vector3d());
            return new Vec3(v.x, v.y, v.z);
        }
    }

    // Fade the orbital plane and phase together when entering or leaving interplanetary flight.
    static StationFrame handoff(Body body, double seconds, double t, double ticks) {
        if (!OrbitDimensions.isOrbit(body.dimension()) || t >= 1) return null;
        double elapsed = ticks / 20.0;
        // Wrap only at the transfer boundary so the blend stays continuous across a full orbit.
        double phase = Math.IEEEremainder(stationPhase(seconds - elapsed), Math.TAU);
        return new StationFrame(PlanetModel.forBody(body), phase + elapsed * STATION_RADIANS_PER_SECOND,
                1 - t * t * (3 - 2 * t));
    }

    /** Keep the same sky in the station and the travel dimension during a local transfer. */
    static boolean render(ClientLevel level, float partialTick, Matrix4f view, Camera camera, Matrix4f projection) {
        var key = level.dimension();
        double seconds = (level.getGameTime() + (double)partialTick) / 20.0;
        double height = OrbitDimensions.ALTITUDE_METRES;
        boolean inStation = OrbitDimensions.isOrbit(key);
        if (!inStation) {
            if (camera.getEntity() == null || !(camera.getEntity().getVehicle() instanceof RocketEntity rocket)) return false;
            var route = rocket.spaceTravelRoute().orElse(null);
            if (route == null || !route.isSurfaceTransfer()) return false;
            key = OrbitDimensions.isOrbit(route.origin().dimension()) ? route.origin().dimension() : route.destination().dimension();
            if (!OrbitDimensions.isOrbit(key)) return false;
            var sample = SpaceTravelTrajectory.flight(route, seconds, rocket.spaceTravelProgress(partialTick), rocket.hasCreativeEngine(), rocket.spaceTravelDurationTicks());
            height = sample.observer().y - sample.origin().y - PlanetModel.forBody(route.origin()).radiusOr(route.origin().radiusEarths());
        }
        if (sky == null || !key.equals(sky.key)) {
            var system = OrbitDimensions.solar(key) == null ? remote : SpaceTravelTrajectory.SOLAR;
            sky = new Sky(key, system);
        }
        if (!inStation && sky.primary == null) return false;
        var station = StationFrame.at(sky.primary == null ? PlanetModel.OTHER : sky.primary.model, seconds);
        var frame = station.view(view);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try (var renderer = new PlanetRenderer(frame, projection, seconds)) {
            renderer.background();
            if (sky.primary != null) {
                sky.draw(renderer, seconds, station, height);
                if (!inStation) SpaceTravelHud.track(frame, projection, sky.primary.offset, sky.primary.radius);
            }
        } finally {
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
        }
        return true;
    }

    private static final class Sky {
        final ResourceKey<Level> key;
        final List<Visual> bodies = new ArrayList<>();
        Visual primary;

        Sky(ResourceKey<Level> key, StarSystemSnapshot system) {
            this.key = key;
            if (system == null) return;
            double radius = system.solar() ? PlanetModel.SUN.radius : system.starRadiusEarths() * PlanetModel.EARTH.radius;
            bodies.add(new Visual(null, PlanetModel.SUN, radius, system.starColor()));
            for (var planet : system.planets()) {
                add(new Anchor(system.name(), planet, null));
                for (var moon : planet.moons()) add(new Anchor(system.name(), planet, moon));
            }
        }

        private void add(Anchor anchor) {
            Body body = anchor.body(anchor.orbit());
            var model = PlanetModel.forBody(body);
            var visual = new Visual(body, model, model.radiusOr(body.radiusEarths()), body.mapColor());
            bodies.add(visual);
            if (key.equals(body.dimension())) {
                primary = visual;
            }
        }

        private void draw(PlanetRenderer renderer, double seconds, StationFrame station, double height) {
            Vec3 radial = station.toSpace(new Vec3(0, primary.radius + height, 0));
            Vec3 observer = SpaceTravelTrajectory.positionMetres(primary.body, seconds).add(radial);
            for (var visual : bodies) {
                Vec3 center = visual.body == null ? Vec3.ZERO : SpaceTravelTrajectory.positionMetres(visual.body, seconds);
                // Preserve exact local positioning even in the outermost Oort orbits.
                visual.offset = visual == primary ? radial.scale(-1) : center.subtract(observer);
                visual.light = center.normalize().scale(-1);
            }
            bodies.sort(Visual.FAR_FIRST);
            for (var visual : bodies) {
                renderer.draw(visual.model, visual.offset, visual.radius, visual.light, visual.color, 1,
                        visual == primary || visual.model != PlanetModel.OTHER);
            }
        }
    }

    private static final class Visual {
        static final Comparator<Visual> FAR_FIRST = Comparator.comparingDouble((Visual body) -> body.offset.lengthSqr()).reversed();
        final Body body;
        final PlanetModel model;
        final double radius;
        final int color;
        Vec3 offset;
        Vec3 light;

        Visual(Body body, PlanetModel model, double radius, int color) {
            this.body = body;
            this.model = model;
            this.radius = radius;
            this.color = color;
        }
    }
}
