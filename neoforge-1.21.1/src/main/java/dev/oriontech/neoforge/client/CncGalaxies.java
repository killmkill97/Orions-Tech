package dev.oriontech.neoforge.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.SplittableRandom;
import net.minecraft.client.Minecraft;
import org.joml.Vector3f;

/** Local coordinates in the CNC sphere. No simulation or particles are attached to the world. */
final class CncGalaxies {
    private static final double TAU = 2 * Math.PI;
    private static final int BANDS = 128;
    private static final int MILKY = 1, ANDROMEDA = 2, TRIANGULUM = 3, CLOUD = 4, DWARF = 5;
    private static final Vector3f UP = new Vector3f(0, 1, 0);
    static final CncGalaxies MILKY_WAY = new CncGalaxies(
            new Galaxy(MILKY, new Vector3f(), UP, 13.5f, 1000, 4200));

    // Approximate heliocentric distances (kpc), galactic longitudes and latitudes (degrees).
    // https://home.ifa.hawaii.edu/users/barnes/ast626_09/MorphEnv.pdf, table 4.1
    // Project the centres at 55 kpc/block. Radii and orientations are visual estimates.
    private static final float KPC = 55;
    static final CncGalaxies LOCAL_GROUP = new CncGalaxies(
            new Galaxy(MILKY, centre(8, 0, 0), UP, 16/KPC, 1000, 960),
            new Galaxy(ANDROMEDA, centre(770, 121, -22), new Vector3f(.67f, .60f, -.44f), 30/KPC, 1420, 1280),
            new Galaxy(TRIANGULUM, centre(850, 134, -31), new Vector3f(.29f, .9f, -.32f), 9/KPC, 850, 480),
            cloud(50, 280, -33, 5, 745),    // Large Magellanic Cloud
            cloud(63, 303, -44, 3, 1010),   // Small Magellanic Cloud
            dwarf(830, 121, -21),           // M110
            dwarf(800, 121.2, -21.9),       // M32
            cloud(500, 25, -18, 3, 1170),   // NGC 6822
            cloud(660, 119, -3, 2, 980),    // IC 10
            dwarf(620, 121, -15),           // NGC 185
            dwarf(760, 120, -14),           // NGC 147
            dwarf(30, 6, -14),              // Sagittarius
            cloud(715, 130, -61, 2, 1380),  // IC 1613
            cloud(950, 76, -74, 2, 1510),   // WLM
            dwarf(760, 95, -44),            // Pegasus
            dwarf(140, 237, -66),           // Fornax
            dwarf(790, 122, -25),           // And I
            dwarf(270, 226, 49),            // Leo I
            dwarf(760, 110, -10),           // And VII
            dwarf(775, 106, -36),           // And VI
            dwarf(680, 129, -29),           // And II
            dwarf(88, 288, -83),            // Sculptor
            dwarf(76, 86, 35),              // Draco
            dwarf(76, 105, 45),             // Ursa Minor
            dwarf(105, 260, -22),           // Carina
            dwarf(233, 220, 67),            // Leo II
            dwarf(86, 243, 42));            // Sextans

    private static Vector3f centre(double distance, double longitude, double latitude) {
        double l = Math.toRadians(longitude - 121), b = Math.toRadians(latitude);
        double plane = distance * Math.cos(b);
        return new Vector3f((float)(plane * Math.cos(l) - 330), (float)(distance * Math.sin(b) + 135),
                (float)(plane * Math.sin(l))).div(KPC);
    }

    private static Galaxy cloud(double distance, double longitude, double latitude, float radius, int period) {
        return new Galaxy(CLOUD, centre(distance, longitude, latitude), new Vector3f(-.3f,.8f,-.5f),
                radius / KPC, period, 48);
    }

    private static Galaxy dwarf(double distance, double longitude, double latitude) {
        return new Galaxy(DWARF, centre(distance, longitude, latitude), UP, 1.4f / KPC, 0, 0);
    }

    private final Galaxy[] galaxies;

    private CncGalaxies(Galaxy... galaxies) { this.galaxies = galaxies; }

    void clouds(VertexConsumer out, PoseStack.Pose frame, double ticks, int scale) {
        for (var galaxy : galaxies) galaxy.clouds(out, frame, ticks, galaxy.radius * scale);
    }

    void stars(VertexConsumer out, PoseStack.Pose frame, double ticks, int scale) {
        float projection = Math.abs(RenderSystem.getProjectionMatrix().m11())
                * Minecraft.getInstance().getMainRenderTarget().height * .5f;
        for (var galaxy : galaxies) galaxy.stars(out, frame, ticks, galaxy.radius * scale, projection);
    }

    private record Star(int band, float x, float y, float z, int color, float spread, Vector3f position) {}

    private static final class Galaxy {
        final int kind, period;
        final Vector3f centre, up, right, forward;
        final float radius;
        final Star[] stars;
        final float[] cos, sin;
        final Vector3f point = new Vector3f();
        double lastUpdate = Double.NaN;

        Galaxy(int kind, Vector3f centre, Vector3f normal, float radius, int period, int count) {
            this.kind = kind;
            this.centre = centre;
            this.radius = radius;
            this.period = period;
            up = new Vector3f(normal).normalize();
            right = new Vector3f(up.y, -up.x, 0).normalize();
            forward = new Vector3f(right).cross(up);
            stars = new Star[count];
            sin = new float[count == 0 ? 0 : BANDS];
            cos = new float[sin.length];
            var random = new SplittableRandom(7183L * kind + period);
            for (int i = 0; i < count; i++) {
                double angle = random.nextDouble() * TAU;
                float r = .022f + .95f * (float)Math.sqrt(random.nextDouble() * random.nextDouble());
                float height = (float)random.nextGaussian() * (.016f + .05f * (1-r) * (1-r));
                int color = switch (random.nextInt(10)) {
                    case 0 -> 0xffada0;
                    case 1, 2 -> 0xffddad;
                    case 3 -> 0xb396fc;
                    default -> 0x9dcaff;
                };
                float light = (float)Math.pow(random.nextDouble(), 5);
                int alpha = (int)(63 + 187 * light);
                stars[i] = new Star((int)(r * BANDS), (float)Math.cos(angle)*r, height,
                        (float)Math.sin(angle)*r, alpha << 24 | color, .43f + .78f * light, new Vector3f());
            }
        }

        void clouds(VertexConsumer out, PoseStack.Pose frame, double ticks, float size) {
            float phase = period == 0 ? 0 : (float)(ticks % period * TAU / period);
            for (int corner : CncRenderer.CORNERS) {
                int x = corner & 1, y = (corner >> 1) & 1, z = (corner >> 2) & 1;
                out.addVertex(frame, centre.x + (2*x-1)*size, centre.y + (2*y-1)*size, centre.z + (2*z-1)*size)
                        .setUv(size, phase).setColor(x*255, y*255, z*255, kind).setNormal(up.x, up.y, up.z);
            }
        }

        // A rising inner rotation curve flattens in the outer disc. The density wave has its own
        // pattern speed, so the stars cross the arms without winding the arms into a tight coil.
        void update(double ticks) {
            if (ticks == lastUpdate) return;
            lastUpdate = ticks;
            for (int i = 0; i < sin.length; i++) {
                double r = (i + .5) / BANDS;
                double orbit = period * Math.sqrt(r*r + .12*.12) / .62;
                double phase = ticks % orbit * TAU / orbit;
                sin[i] = (float)Math.sin(phase);
                cos[i] = (float)Math.cos(phase);
            }
            for (var star : stars) {
                float c = cos[star.band], s = sin[star.band];
                star.position.set(right).mul(star.x*c - star.z*s)
                        .fma(star.x*s + star.z*c, forward).fma(star.y, up);
            }
        }

        void stars(VertexConsumer out, PoseStack.Pose frame, double ticks, float size, float projection) {
            var pose = frame.pose();
            float x = pose.m30() + centre.x, y = pose.m31() + centre.y, z = pose.m32() + centre.z;
            float distance = Math.max(.001f, Vector3f.length(x, y, z));
            float pixels = projection * size / distance;
            // Crossfade unresolved galaxies into a soft core as their projected radius shrinks.
            if (pixels < 24) {
                float glow = kind == DWARF ? 1.13f : kind == CLOUD ? 1.5f : 1.95f;
                int color = kind == DWARF ? 0xffcf9d : kind == CLOUD ? 0x95ccff : 0xffefcc;
                int alpha = Math.round(240 * Math.min(1, (24 - pixels) / 14));
                CncRenderer.point(out, frame, centre, .000001f, (alpha << 24) | color, glow);
            }
            if (stars.length == 0 || pixels <= 10) return;
            // Thin edge-on discs cover fewer pixels. Avoid washing out the dust lanes with point lights.
            float inclination = Math.max(.12f, Math.abs(up.dot(x, y, z)) / distance);
            float coverage = pixels * pixels * inclination / (4 * stars.length);
            float visibility = Math.min(1, (pixels - 10) / 14) * Math.min(1, (float)Math.sqrt(coverage));
            update(ticks);
            for (var star : stars) {
                int alpha = Math.round((star.color >>> 24) * visibility);
                point.set(centre).fma(size, star.position);
                CncRenderer.point(out, frame, point, .000001f, alpha << 24 | (star.color & 0xffffff), star.spread);
            }
        }
    }
}
