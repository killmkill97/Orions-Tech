package dev.spacedcore.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import dev.spacedcore.SpacedCore;
import dev.spacedcore.rocket.RocketEntity;
import dev.spacedcore.space.PlanetaryTravelRoute;
import dev.spacedcore.space.PlanetSnapshot;
import dev.spacedcore.space.SolarSystemCatalog;
import dev.spacedcore.space.SpaceTravelTrajectory;
import dev.spacedcore.space.DynamicPlanetDimensionManager;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Renders a camera-fixed route where the origin recedes and the destination approaches. */
public final class SpaceTravelSkyRenderer {
    private static final ResourceLocation EARTH_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "spaced_core", "textures/environment/space_earth.png"
    );
    private static final ResourceLocation MOON_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "spaced_core", "textures/environment/space_moon.png"
    );
    private static final ResourceLocation MERCURY_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "spaced_core", "textures/environment/space_mercury.png"
    );
    private static final ResourceLocation VENUS_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "spaced_core", "textures/environment/space_venus.png"
    );
    private static final ResourceLocation MARS_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "spaced_core", "textures/environment/space_mars.png"
    );
    private static final ResourceLocation JUPITER_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "spaced_core", "textures/environment/space_jupiter.png"
    );
    private static final ResourceLocation SATURN_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "spaced_core", "textures/environment/space_saturn.png"
    );
    private static final ResourceLocation URANUS_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "spaced_core", "textures/environment/space_uranus.png"
    );
    private static final ResourceLocation NEPTUNE_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "spaced_core", "textures/environment/space_neptune.png"
    );
    private static final double EARTH_RADIUS_KM = 6_371.0D;
    private static final double KILOMETERS_PER_AU = 149_597_870.7D;
    private static final double SUN_RADIUS_KM = 696_340.0D;
    private static final double EARTH_MOON_DISTANCE_KM = 384_400.0D;
    private static final double EARTH_SUN_DISTANCE_KM = 149_597_870.0D;
    private static final double PLANET_RENDER_DISTANCE = SpaceTravelTrajectory.CELESTIAL_RENDER_DISTANCE;
    private static final double CELESTIAL_PRESENTATION_SCALE = 20.0D;
    /** One astronomical unit is represented by four sky-space units around the Sun. */
    private static final double ORBITAL_PRESENTATION_SCALE = 4.0D;
    private static final double DEPARTURE_ALTITUDE_KM = 8.0D;
    private static final double ENTRY_ALTITUDE_KM = 2.0D;
    private static final int SUN_DISC_SEGMENTS = 32;
    private static final int SUN_HALO_SEGMENTS = 32;
    private static final float SUN_HALO_ALPHA = 48.0F;
    /** Beyond this presentation distance the Sun reads as a star and gets a subtle cross flare. */
    private static final double SUN_FLARE_DISTANCE = 48.0D;
    /** Minimum on-screen dimensions of the distant Sun's cross flare. */
    private static final float SUN_FLARE_MIN_SIZE_PIXELS = 8.0F;
    private static final float SUN_FLARE_MIN_THICKNESS_PIXELS = 2.0F;
    /**
     * The rendered solar system is a flat disk.  Keep its two in-plane axes
     * horizontal in Minecraft so every body's orbital Y coordinate matches
     * the Sun's and interplanetary routes never acquire an artificial climb
     * or descent from the old camera-tilted basis.
     */
    private static final Vec3 ORBITAL_BASIS_U = new Vec3(1.0D, 0.0D, 0.0D);
    private static final Vec3 ORBITAL_BASIS_V = new Vec3(0.0D, 0.0D, 1.0D);
    private static final List<PlanetSnapshot> SOLAR_PLANETS =
            SolarSystemCatalog.snapshot().planets().subList(0, 8);

    private SpaceTravelSkyRenderer() {
    }

    public static void render(ClientLevel level, float partialTick, Matrix4f modelViewMatrix, Matrix4f projectionMatrix) {
        PoseStack poseStack = new PoseStack();
        poseStack.mulPose(modelViewMatrix);
        RocketEntity rocket = travellingRocket();
        PlanetaryTravelRoute route = rocket == null
                ? PlanetaryTravelRoute.legacyEarthToMoon()
                : rocket.spaceTravelRoute().orElseGet(PlanetaryTravelRoute::legacyEarthToMoon);
        float progress = rocket == null ? 0.0F : rocket.spaceTravelProgress(partialTick);
        Vec3 sunDirection = directionFromAngles(-70.0D, 102.0D);
        Vec3 basisU = ORBITAL_BASIS_U;
        Vec3 basisV = ORBITAL_BASIS_V;
        double elapsedSeconds = (level.getGameTime() + partialTick) / 20.0D;
        Vec3 originOrbit = heliocentricPosition(route.origin(), elapsedSeconds, basisU, basisV);
        Vec3 destinationOrbit = heliocentricPosition(route.destination(), elapsedSeconds, basisU, basisV);
        Vec3 routeVector = destinationOrbit.subtract(originOrbit);
        Vec3 routeDirection = routeVector.lengthSqr() <= 1.0E-8D
                ? SpaceTravelTrajectory.destinationDirection(level.getGameTime(), partialTick)
                : routeVector.normalize();
        float destinationYaw = yaw(routeDirection);
        float destinationPitch = pitch(routeDirection);
        Vec3 sunPosition = sunDirection.scale(PLANET_RENDER_DISTANCE);
        Vec3 originScenePosition = sunPosition.add(originOrbit.scale(ORBITAL_PRESENTATION_SCALE));
        Vec3 destinationScenePosition = sunPosition.add(destinationOrbit.scale(ORBITAL_PRESENTATION_SCALE));
        SolarRoutePath solarRoute = SolarRoutePath.create(
                originScenePosition,
                destinationScenePosition,
                sunPosition,
                basisU,
                basisV,
                SUN_RADIUS_KM / KILOMETERS_PER_AU * ORBITAL_PRESENTATION_SCALE
        );
        Vec3 cameraOrbitPosition = rocket == null
                ? Vec3.ZERO
                : solarRoute.position(progress);
        Vec3 originRelative = originScenePosition.subtract(cameraOrbitPosition);
        Vec3 destinationRelative = destinationScenePosition.subtract(cameraOrbitPosition);
        Vec3 originDirection = originRelative.lengthSqr() <= 1.0E-8D
                ? routeDirection.scale(-1.0D)
                : originRelative.normalize();
        Vec3 destinationDirection = destinationRelative.lengthSqr() <= 1.0E-8D
                ? routeDirection
                : destinationRelative.normalize();
        destinationYaw = yaw(destinationDirection);
        destinationPitch = pitch(destinationDirection);
        float originYaw = yaw(originDirection);
        float originPitch = pitch(originDirection);
        double originRadius = route.origin().radiusEarths() * EARTH_RADIUS_KM;
        double destinationRadius = route.destination().radiusEarths() * EARTH_RADIUS_KM;
        double routeDistance = Math.max(
                EARTH_MOON_DISTANCE_KM,
                solarRoute.length() / ORBITAL_PRESENTATION_SCALE * KILOMETERS_PER_AU
        );
        double originDistance = lerp(
                originRadius + DEPARTURE_ALTITUDE_KM,
                routeDistance - (destinationRadius + ENTRY_ALTITUDE_KM),
                progress
        );
        double destinationDistance = lerp(
                routeDistance - (originRadius + DEPARTURE_ALTITUDE_KM),
                destinationRadius + ENTRY_ALTITUDE_KM,
                progress
        );

        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // Draw the star before the planets.  Sky rendering keeps depth writes
        // disabled, so draw order is the occlusion order for these billboards.
        // This prevents the Sun from being unconditionally painted over every
        // other body simply because it used to be rendered last.
        renderSunAtPosition(
                poseStack,
                projectionMatrix,
                sunPosition.subtract(cameraOrbitPosition),
                SUN_RADIUS_KM
        );
        renderSolarSystem(poseStack, projectionMatrix, level, partialTick, cameraOrbitPosition, route);
        renderBody(
                poseStack,
                projectionMatrix,
                texture(route.origin()),
                color(route.origin()),
                originYaw,
                originPitch,
                apparentRadius(originRadius, originDistance)
        );
        renderBody(
                poseStack,
                projectionMatrix,
                texture(route.destination()),
                color(route.destination()),
                destinationYaw,
                destinationPitch,
                apparentRadius(destinationRadius, destinationDistance)
        );
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
    }

    /** Renders the eight real planets on a compact, horizontal heliocentric sky projection. */
    private static void renderSolarSystem(
            PoseStack poseStack,
            Matrix4f projectionMatrix,
            ClientLevel level,
            float partialTick,
            Vec3 cameraPosition,
        PlanetaryTravelRoute route
    ) {
        Vec3 sunDirection = directionFromAngles(-70.0D, 102.0D);
        Vec3 basisU = ORBITAL_BASIS_U;
        Vec3 basisV = ORBITAL_BASIS_V;
        double elapsedSeconds = (level.getGameTime() + partialTick) / 20.0D;
        for (PlanetSnapshot planet : SOLAR_PLANETS) {
            if (isRouteBody(planet, route.origin()) || isRouteBody(planet, route.destination())) {
                // The route endpoints are rendered separately at their travel
                // distance.  Do not draw the same planet a second time from
                // the background system layer.
                continue;
            }
            double orbitalPeriodSeconds = orbitalPeriodSeconds(planet);
            double phase = planet.orbitalPhaseRadians()
                    + elapsedSeconds * (Math.PI * 2.0D / orbitalPeriodSeconds);
            double orbitRadius = planet.orbitalDistanceAu() * ORBITAL_PRESENTATION_SCALE;
            Vec3 center = sunDirection.scale(PLANET_RENDER_DISTANCE)
                    .add(basisU.scale(Math.cos(phase) * orbitRadius))
                    .add(basisV.scale(Math.sin(phase) * orbitRadius))
                    .subtract(cameraPosition);
            renderBodyAtPosition(
                    poseStack,
                    projectionMatrix,
                    texture(planet),
                    0xFFFFFF,
                    center,
                    planet.radiusEarths() * EARTH_RADIUS_KM
            );
        }
    }

    private static boolean isRouteBody(PlanetSnapshot planet, PlanetaryTravelRoute.Body body) {
        ResourceLocation routeDimension = body.dimension().location();
        ResourceLocation planetDimension = "earth".equals(planet.name())
                ? ResourceLocation.withDefaultNamespace("overworld")
                : DynamicPlanetDimensionManager.solarPlanetDimensionKey(planet.name()).location();
        return routeDimension.equals(planetDimension);
    }

    private static RocketEntity travellingRocket() {
        Entity vehicle = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getVehicle();
        return vehicle instanceof RocketEntity rocket ? rocket : null;
    }

    private static float apparentRadius(double radiusKm, double distanceKm) {
        return (float) (CELESTIAL_PRESENTATION_SCALE
                * PLANET_RENDER_DISTANCE
                * Math.tan(Math.atan(radiusKm / Math.max(1.0D, distanceKm))));
    }

    private static double orbitalPeriodSeconds(PlanetSnapshot planet) {
        return Math.max(
                1.0D,
                Math.PI * 2.0D * planet.orbitalDistanceAu() * KILOMETERS_PER_AU
                        / Math.max(0.001D, planet.orbitalSpeedKmPerSecond())
        );
    }

    /** Returns a body's heliocentric position in AU on the rendered orbital plane. */
    private static Vec3 heliocentricPosition(
            PlanetaryTravelRoute.Body body,
            double elapsedSeconds,
            Vec3 basisU,
            Vec3 basisV
    ) {
        if (body.kind() == PlanetaryTravelRoute.Kind.MOON) {
            PlanetSnapshot earth = SolarSystemCatalog.snapshot().planets().get(SolarSystemCatalog.EARTH_INDEX);
            Vec3 earthPosition = orbitalPosition(
                    earth.orbitalDistanceAu(),
                    earth.orbitalSpeedKmPerSecond(),
                    earth.orbitalPhaseRadians(),
                    elapsedSeconds,
                    basisU,
                    basisV
            );
            return earthPosition.add(orbitalPosition(
                    body.orbitalDistanceAu(),
                    body.orbitalSpeedKmPerSecond(),
                    body.orbitalPhaseRadians(),
                    elapsedSeconds,
                    basisU,
                    basisV
            ));
        }
        return orbitalPosition(
                body.orbitalDistanceAu(),
                body.orbitalSpeedKmPerSecond(),
                body.orbitalPhaseRadians(),
                elapsedSeconds,
                basisU,
                basisV
        );
    }

    private static Vec3 orbitalPosition(
            double distanceAu,
            double speedKmPerSecond,
            double phase,
            double elapsedSeconds,
            Vec3 basisU,
            Vec3 basisV
    ) {
        if (distanceAu <= 0.0D) {
            return Vec3.ZERO;
        }
        double angularVelocity = speedKmPerSecond / (distanceAu * KILOMETERS_PER_AU);
        double angle = phase + elapsedSeconds * angularVelocity;
        return basisU.scale(Math.cos(angle) * distanceAu)
                .add(basisV.scale(Math.sin(angle) * distanceAu));
    }

    private static float yaw(Vec3 direction) {
        return (float) Math.toDegrees(Math.atan2(direction.x, direction.z));
    }

    private static float pitch(Vec3 direction) {
        return (float) Math.toDegrees(Math.atan2(
                Math.sqrt(direction.x * direction.x + direction.z * direction.z),
                direction.y
        ));
    }

    private static Vec3 directionFromAngles(double yawDegrees, double pitchDegrees) {
        double yaw = Math.toRadians(yawDegrees);
        double pitch = Math.toRadians(pitchDegrees);
        double horizontal = Math.sin(pitch);
        return new Vec3(
                Math.sin(yaw) * horizontal,
                Math.cos(pitch),
                Math.cos(yaw) * horizontal
        ).normalize();
    }

    private static ResourceLocation texture(PlanetSnapshot planet) {
        return switch (planet.name()) {
            case "mercury" -> MERCURY_TEXTURE;
            case "venus" -> VENUS_TEXTURE;
            case "earth" -> EARTH_TEXTURE;
            case "mars" -> MARS_TEXTURE;
            case "jupiter" -> JUPITER_TEXTURE;
            case "saturn" -> SATURN_TEXTURE;
            case "uranus" -> URANUS_TEXTURE;
            case "neptune" -> NEPTUNE_TEXTURE;
            default -> MOON_TEXTURE;
        };
    }

    private static ResourceLocation texture(PlanetaryTravelRoute.Body body) {
        if (body.kind() == PlanetaryTravelRoute.Kind.EARTH) {
            return EARTH_TEXTURE;
        }
        if (body.kind() == PlanetaryTravelRoute.Kind.MOON) {
            return MOON_TEXTURE;
        }
        String path = body.dimension().location().getPath();
        String planetName = path.startsWith("planet/") ? path.substring("planet/".length()) : path;
        return switch (planetName) {
            case "mercury" -> MERCURY_TEXTURE;
            case "venus" -> VENUS_TEXTURE;
            case "mars" -> MARS_TEXTURE;
            case "jupiter" -> JUPITER_TEXTURE;
            case "saturn" -> SATURN_TEXTURE;
            case "uranus" -> URANUS_TEXTURE;
            case "neptune" -> NEPTUNE_TEXTURE;
            default -> MOON_TEXTURE;
        };
    }

    private static int color(PlanetaryTravelRoute.Body body) {
        // Old saved routes can identify the Moon dimension as a generic
        // PLANET.  Its map-marker color was then multiplied into the lunar
        // photo and produced the blue Moon seen on Moon -> Earth flights.
        if (MOON_TEXTURE.equals(texture(body))) {
            return 0xFFFFFF;
        }
        return body.kind() == PlanetaryTravelRoute.Kind.PLANET ? body.mapColor() : 0xFFFFFF;
    }

    private static void renderBody(
            PoseStack poseStack,
            Matrix4f projectionMatrix,
            ResourceLocation texture,
            int color,
            float yaw,
            float pitch,
            float radius
    ) {
        renderBody(poseStack, projectionMatrix, texture, color, yaw, pitch, radius, (float) PLANET_RENDER_DISTANCE);
    }

    private static void renderBody(
            PoseStack poseStack,
            Matrix4f projectionMatrix,
            ResourceLocation texture,
            int color,
            float yaw,
            float pitch,
            float radius,
            float renderDistance
    ) {
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        Matrix4f matrix = poseStack.last().pose();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(
                ((color >> 16) & 0xFF) / 255.0F,
                ((color >> 8) & 0xFF) / 255.0F,
                (color & 0xFF) / 255.0F,
                1.0F
        );
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.addVertex(matrix, -radius, renderDistance, -radius).setUv(0.0F, 0.0F);
        buffer.addVertex(matrix, radius, renderDistance, -radius).setUv(1.0F, 0.0F);
        buffer.addVertex(matrix, radius, renderDistance, radius).setUv(1.0F, 1.0F);
        buffer.addVertex(matrix, -radius, renderDistance, radius).setUv(0.0F, 1.0F);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        poseStack.popPose();
    }

    private static void renderBodyAtPosition(
            PoseStack poseStack,
            Matrix4f projectionMatrix,
            ResourceLocation texture,
            int color,
            Vec3 position,
            double radiusKm
    ) {
        double renderDistance = Math.max(1.0D, position.length());
        Vec3 direction = position.lengthSqr() <= 1.0E-6D
                ? SpaceTravelTrajectory.destinationDirection()
                : position.scale(1.0D / renderDistance);
        double physicalDistance = Math.max(
                1.0D,
                renderDistance / ORBITAL_PRESENTATION_SCALE * KILOMETERS_PER_AU
        );
        float radius = (float) Math.max(
                0.035D,
                Math.min(96.0D, apparentRadius(radiusKm, physicalDistance))
        );
        renderBody(
                poseStack,
                projectionMatrix,
                texture,
                color,
                yaw(direction),
                pitch(direction),
                radius,
                (float) renderDistance
        );
    }

    /** Draws the Sun as a clean white disk instead of using vanilla's square sun texture. */
    private static void renderSunAtPosition(
            PoseStack poseStack,
            Matrix4f projectionMatrix,
            Vec3 position,
            double radiusKm
    ) {
        double renderDistance = Math.max(1.0D, position.length());
        Vec3 direction = position.lengthSqr() <= 1.0E-6D
                ? SpaceTravelTrajectory.destinationDirection()
                : position.scale(1.0D / renderDistance);
        double physicalDistance = Math.max(
                1.0D,
                renderDistance / ORBITAL_PRESENTATION_SCALE * KILOMETERS_PER_AU
        );
        // Unlike the enlarged planet presentation, the Sun uses the actual
        // perspective projection: scene distance multiplied by its angular
        // radius.  This preserves the real Sun-to-planet size relationship.
        float radius = (float) Math.max(
                0.035D,
                Math.min(96.0D, renderDistance * Math.tan(Math.atan(radiusKm / physicalDistance)))
        );
        float yaw = yaw(direction);
        float pitch = pitch(direction);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        if (renderDistance >= SUN_FLARE_DISTANCE) {
            renderSunFlare(poseStack, projectionMatrix, yaw, pitch, radius, renderDistance);
        }
        renderSunHalo(poseStack, yaw, pitch, radius, (float) renderDistance);
        renderSunDisc(poseStack, yaw, pitch, radius, (float) renderDistance);
    }

    /** Adds a soft, translucent ring around the solar disk for a star-like glow. */
    private static void renderSunHalo(
            PoseStack poseStack,
            float yaw,
            float pitch,
            float radius,
            float renderDistance
    ) {
        float innerRadius = radius * 1.02F;
        float outerRadius = radius * 1.75F;
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        Matrix4f matrix = poseStack.last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().begin(
                VertexFormat.Mode.TRIANGLE_STRIP,
                DefaultVertexFormat.POSITION_COLOR
        );
        for (int segment = 0; segment <= SUN_HALO_SEGMENTS; segment++) {
            double angle = Math.PI * 2.0D * segment / SUN_HALO_SEGMENTS;
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            buffer.addVertex(matrix, cos * outerRadius, renderDistance, sin * outerRadius)
                    .setColor(255, 255, 255, 0);
            buffer.addVertex(matrix, cos * innerRadius, renderDistance, sin * innerRadius)
                    .setColor(255, 255, 255, (int) SUN_HALO_ALPHA);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        poseStack.popPose();
    }

    private static void renderSunDisc(
            PoseStack poseStack,
            float yaw,
            float pitch,
            float radius,
            float renderDistance
    ) {
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        Matrix4f matrix = poseStack.last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().begin(
                VertexFormat.Mode.TRIANGLE_FAN,
                DefaultVertexFormat.POSITION_COLOR
        );
        buffer.addVertex(matrix, 0.0F, renderDistance, 0.0F).setColor(255, 255, 255, 255);
        for (int segment = 0; segment <= SUN_DISC_SEGMENTS; segment++) {
            double angle = Math.PI * 2.0D * segment / SUN_DISC_SEGMENTS;
            buffer.addVertex(
                    matrix,
                    (float) Math.cos(angle) * radius,
                    renderDistance,
                    (float) Math.sin(angle) * radius
            ).setColor(255, 255, 255, 255);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        poseStack.popPose();
    }

    /** Draws two transparent gradient bars so a distant Sun has a restrained '+'-shaped flare. */
    private static void renderSunFlare(
            PoseStack poseStack,
            Matrix4f projectionMatrix,
            float yaw,
            float pitch,
            float sunRadius,
            double renderDistance
    ) {
        double distanceProgress = Math.clamp(
                (renderDistance - SUN_FLARE_DISTANCE) / (PLANET_RENDER_DISTANCE * 0.75D),
                0.0D,
                1.0D
        );
        float minimumHalfLength = worldHalfExtentForPixels(
                projectionMatrix, renderDistance, SUN_FLARE_MIN_SIZE_PIXELS
        );
        float minimumHalfWidth = worldHalfExtentForPixels(
                projectionMatrix, renderDistance, SUN_FLARE_MIN_THICKNESS_PIXELS
        );
        float halfLength = Math.max(
                minimumHalfLength,
                sunRadius * (5.0F + (float) distanceProgress * 5.0F)
        );
        float halfWidth = Math.max(minimumHalfWidth, sunRadius * 0.16F);

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        Matrix4f matrix = poseStack.last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().begin(
                VertexFormat.Mode.TRIANGLES,
                DefaultVertexFormat.POSITION_COLOR
        );
        addFlareBar(buffer, matrix, (float) renderDistance, halfLength, halfWidth, true);
        addFlareBar(buffer, matrix, (float) renderDistance, halfLength, halfWidth, false);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        poseStack.popPose();
    }

    /** Converts a full screen-space size into the corresponding local half-extent. */
    private static float worldHalfExtentForPixels(
            Matrix4f projectionMatrix,
            double renderDistance,
            float pixels
    ) {
        int framebufferHeight = Minecraft.getInstance().getWindow().getHeight();
        float focalLength = projectionMatrix.m11();
        if (framebufferHeight <= 0 || !Float.isFinite(focalLength) || focalLength <= 0.0F) {
            // The normal render path always has a valid projection and window;
            // this fallback keeps the flare visible during early client setup.
            return (float) (pixels * renderDistance / (PLANET_RENDER_DISTANCE * 10.0D));
        }
        return (float) (pixels * renderDistance / (framebufferHeight * focalLength));
    }

    private static void addFlareBar(
            BufferBuilder buffer,
            Matrix4f matrix,
            float renderDistance,
            float halfLength,
            float halfWidth,
            boolean horizontal
    ) {
        float x1 = horizontal ? -halfLength : -halfWidth;
        float z1 = horizontal ? -halfWidth : -halfLength;
        float x2 = horizontal ? halfLength : halfWidth;
        float z2 = horizontal ? halfWidth : halfLength;
        // Four triangles provide a soft alpha falloff from the bright center to
        // each transparent end without introducing another texture asset.
        buffer.addVertex(matrix, 0.0F, renderDistance, 0.0F).setColor(255, 255, 255, 135);
        buffer.addVertex(matrix, x1, renderDistance, z1).setColor(255, 255, 255, 0);
        buffer.addVertex(matrix, x2, renderDistance, z1).setColor(255, 255, 255, 0);
        buffer.addVertex(matrix, 0.0F, renderDistance, 0.0F).setColor(255, 255, 255, 135);
        buffer.addVertex(matrix, x2, renderDistance, z1).setColor(255, 255, 255, 0);
        buffer.addVertex(matrix, x2, renderDistance, z2).setColor(255, 255, 255, 0);
        buffer.addVertex(matrix, 0.0F, renderDistance, 0.0F).setColor(255, 255, 255, 135);
        buffer.addVertex(matrix, x2, renderDistance, z2).setColor(255, 255, 255, 0);
        buffer.addVertex(matrix, x1, renderDistance, z2).setColor(255, 255, 255, 0);
        buffer.addVertex(matrix, 0.0F, renderDistance, 0.0F).setColor(255, 255, 255, 135);
        buffer.addVertex(matrix, x1, renderDistance, z2).setColor(255, 255, 255, 0);
        buffer.addVertex(matrix, x1, renderDistance, z1).setColor(255, 255, 255, 0);
    }

    /**
     * A shortest path in the orbital plane which treats the Sun as an
     * obstacle.  A clear route remains a straight chord; a route that would
     * cut through the Sun is replaced with two tangent segments and the
     * shorter arc along the solar surface.
     */
    private static final class SolarRoutePath {
        private static final double FULL_TURN = Math.PI * 2.0D;

        private final Vec3 start;
        private final Vec3 tangentStart;
        private final Vec3 tangentEnd;
        private final Vec3 end;
        private final Vec3 sunCenter;
        private final Vec3 basisU;
        private final Vec3 basisV;
        private final double firstLength;
        private final double arcLength;
        private final double lastLength;
        private final double totalLength;
        private final double arcStartAngle;
        private final double arcDirection;
        private final double radius;

        private SolarRoutePath(
                Vec3 start,
                Vec3 tangentStart,
                Vec3 tangentEnd,
                Vec3 end,
                Vec3 sunCenter,
                Vec3 basisU,
                Vec3 basisV,
                double firstLength,
                double arcLength,
                double lastLength,
                double arcStartAngle,
                double arcDirection,
                double radius
        ) {
            this.start = start;
            this.tangentStart = tangentStart;
            this.tangentEnd = tangentEnd;
            this.end = end;
            this.sunCenter = sunCenter;
            this.basisU = basisU;
            this.basisV = basisV;
            this.firstLength = firstLength;
            this.arcLength = arcLength;
            this.lastLength = lastLength;
            this.totalLength = firstLength + arcLength + lastLength;
            this.arcStartAngle = arcStartAngle;
            this.arcDirection = arcDirection;
            this.radius = radius;
        }

        private static SolarRoutePath create(
                Vec3 start,
                Vec3 end,
                Vec3 sunCenter,
                Vec3 basisU,
                Vec3 basisV,
                double radius
        ) {
            Vec3 startRelative = start.subtract(sunCenter);
            Vec3 endRelative = end.subtract(sunCenter);
            double startX = startRelative.dot(basisU);
            double startY = startRelative.dot(basisV);
            double endX = endRelative.dot(basisU);
            double endY = endRelative.dot(basisV);
            double startDistance = Math.hypot(startX, startY);
            double endDistance = Math.hypot(endX, endY);
            if (radius <= 0.0D || startDistance <= radius || endDistance <= radius
                    || !segmentIntersectsSun(startX, startY, endX, endY, radius)) {
                return direct(start, end, sunCenter, basisU, basisV, radius);
            }

            Vec3[] startTangents = tangentPoints(startX, startY, startDistance, radius, sunCenter, basisU, basisV);
            Vec3[] endTangents = tangentPoints(endX, endY, endDistance, radius, sunCenter, basisU, basisV);
            SolarRoutePath best = null;
            for (Vec3 candidateStart : startTangents) {
                for (Vec3 candidateEnd : endTangents) {
                    double startAngle = Math.atan2(
                            candidateStart.subtract(sunCenter).dot(basisV),
                            candidateStart.subtract(sunCenter).dot(basisU)
                    );
                    double endAngle = Math.atan2(
                            candidateEnd.subtract(sunCenter).dot(basisV),
                            candidateEnd.subtract(sunCenter).dot(basisU)
                    );
                    double counterClockwise = positiveAngle(endAngle - startAngle);
                    for (double direction : new double[]{1.0D, -1.0D}) {
                        double arcAngle = direction > 0.0D
                                ? counterClockwise
                                : FULL_TURN - counterClockwise;
                        double firstLength = start.distanceTo(candidateStart);
                        double arcLength = radius * arcAngle;
                        double lastLength = candidateEnd.distanceTo(end);
                        SolarRoutePath candidate = new SolarRoutePath(
                                start,
                                candidateStart,
                                candidateEnd,
                                end,
                                sunCenter,
                                basisU,
                                basisV,
                                firstLength,
                                arcLength,
                                lastLength,
                                startAngle,
                                direction,
                                radius
                        );
                        if (best == null || candidate.totalLength < best.totalLength) {
                            best = candidate;
                        }
                    }
                }
            }
            return best == null ? direct(start, end, sunCenter, basisU, basisV, radius) : best;
        }

        private static SolarRoutePath direct(
                Vec3 start,
                Vec3 end,
                Vec3 sunCenter,
                Vec3 basisU,
                Vec3 basisV,
                double radius
        ) {
            return new SolarRoutePath(
                    start,
                    null,
                    null,
                    end,
                    sunCenter,
                    basisU,
                    basisV,
                    start.distanceTo(end),
                    0.0D,
                    0.0D,
                    0.0D,
                    0.0D,
                    radius
            );
        }

        private static boolean segmentIntersectsSun(double startX, double startY, double endX, double endY, double radius) {
            double dx = endX - startX;
            double dy = endY - startY;
            double lengthSquared = dx * dx + dy * dy;
            if (lengthSquared <= 1.0E-12D) {
                return Math.hypot(startX, startY) <= radius;
            }
            double amount = Math.clamp(-(startX * dx + startY * dy) / lengthSquared, 0.0D, 1.0D);
            double closestX = startX + dx * amount;
            double closestY = startY + dy * amount;
            return Math.hypot(closestX, closestY) < radius;
        }

        private static Vec3[] tangentPoints(
                double x,
                double y,
                double distance,
                double radius,
                Vec3 center,
                Vec3 basisU,
                Vec3 basisV
        ) {
            double distanceSquared = distance * distance;
            double radialScale = radius * radius / distanceSquared;
            double tangentScale = radius * Math.sqrt(Math.max(0.0D, distanceSquared - radius * radius))
                    / distanceSquared;
            double tangentX = -y;
            double tangentY = x;
            return new Vec3[]{
                    center.add(basisU.scale(radialScale * x + tangentScale * tangentX))
                            .add(basisV.scale(radialScale * y + tangentScale * tangentY)),
                    center.add(basisU.scale(radialScale * x - tangentScale * tangentX))
                            .add(basisV.scale(radialScale * y - tangentScale * tangentY))
            };
        }

        private static double positiveAngle(double angle) {
            double normalized = angle % FULL_TURN;
            return normalized < 0.0D ? normalized + FULL_TURN : normalized;
        }

        private double length() {
            return totalLength;
        }

        private Vec3 position(double progress) {
            double distance = Math.clamp(progress, 0.0D, 1.0D) * totalLength;
            if (tangentStart == null || distance <= firstLength) {
                double amount = firstLength <= 1.0E-9D ? 1.0D : distance / firstLength;
                return interpolate(start, tangentStart == null ? end : tangentStart, amount);
            }
            distance -= firstLength;
            if (distance <= arcLength) {
                double angle = arcStartAngle + arcDirection * distance / Math.max(1.0E-9D, radius);
                return sunCenter
                        .add(basisU.scale(Math.cos(angle) * radius))
                        .add(basisV.scale(Math.sin(angle) * radius));
            }
            distance -= arcLength;
            double amount = lastLength <= 1.0E-9D ? 1.0D : distance / lastLength;
            return interpolate(tangentEnd, end, amount);
        }

        private static Vec3 interpolate(Vec3 start, Vec3 end, double amount) {
            double t = Math.clamp(amount, 0.0D, 1.0D);
            return new Vec3(
                    start.x + (end.x - start.x) * t,
                    start.y + (end.y - start.y) * t,
                    start.z + (end.z - start.z) * t
            );
        }
    }

    private static double lerp(double start, double end, double progress) {
        return start + (end - start) * progress;
    }
}
