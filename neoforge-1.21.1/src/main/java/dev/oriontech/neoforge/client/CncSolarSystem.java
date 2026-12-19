package dev.oriontech.neoforge.client;

import java.util.SplittableRandom;
import org.joml.Vector3f;

/** Fixed J2000 ellipses for the CNC's miniature Solar System, independent of travel and discovery. */
final class CncSolarSystem {
    static final double BLOCKS_PER_AU = 1.0 / 3.0;
    static final double KM_PER_AU = 149_597_870.7;
    static final float SUN_RADIUS = blocks(695_700);
    static final double TICKS_PER_YEAR = 400.0;
    static final int MAIN_COUNT = 448, KUIPER_COUNT = 1792;
    private static final double TAU = Math.PI * 2;

    // Mean radii (km), periods (years), a (AU), e, I, L, longitude of perihelion and ascending node (degrees).
    // https://ssd.jpl.nasa.gov/planets/phys_par.html and https://ssd.jpl.nasa.gov/planets/approx_pos.html
    // The Earth uses the Earth-Moon barycentre. The clock advances mean anomaly, not true anomaly.
    static final Body[] PLANETS = {
        new Body(0xe0d4c9, 2439.4, .2408467, .38709927, .20563593, 7.00497902, 252.2503235, 77.45779628, 48.33076593),
        new Body(0xffcc81, 6051.8, .61519726, .72333566, .00677672, 3.39467605, 181.9790995, 131.60246718, 76.67984255),
        new Body(0x5ccaff, 6371.0084, 1.0000174, 1.00000261, .01671123, -.00001531, 100.46457166, 102.93768193, 0),
        new Body(0xff7851, 3389.5, 1.8808476, 1.52371034, .09339410, 1.84969142, -4.55343205, -23.94362959, 49.55953891),
        new Body(0xffbf92, 69911, 11.862615, 5.20288700, .04838624, 1.30439695, 34.39644051, 14.72847983, 100.47390909),
        new Body(0xffe5a1, 58232, 29.447498, 9.53667594, .05386179, 2.48599187, 49.95424423, 92.59887831, 113.66242448),
        new Body(0x86f4fa, 25362, 84.016846, 19.18916464, .04725744, .77263783, 313.23810451, 170.95427630, 74.01692503),
        new Body(0x669dff, 24622, 164.79132, 30.06992276, .00859048, 1.77004347, -55.12002969, 44.96476227, 131.78422574)
    };
    static final Body[] BELTS = belts();
    private static final BeltSample[] SAMPLES = new BeltSample[BELTS.length];
    private static double lastTime = Double.NaN;

    private CncSolarSystem() {}

    static float blocks(double km) {
        return (float)(km * BLOCKS_PER_AU / KM_PER_AU);
    }

    // All formed controllers share one time sample. No world entities or per-controller particle storage.
    static void update(double ticks) {
        if (ticks == lastTime) return;
        double years = ticks / TICKS_PER_YEAR;
        for (Body planet : PLANETS) planet.advance(years);
        for (int i=0; i<BELTS.length; i++) {
            if (SAMPLES[i] == null) SAMPLES[i] = new BeltSample();
            SAMPLES[i].update(BELTS[i], ticks, i % BeltSample.STEP);
        }
        lastTime = ticks;
    }

    // The shortest sampled orbit lasts over 1,200 ticks. Stagger the Kepler solves across 16 ticks,
    // and use the two endpoints and midpoint to follow the curvature between solves.
    private static final class BeltSample {
        static final int STEP = 16;
        private final Vector3f from = new Vector3f(), middle = new Vector3f(), to = new Vector3f();
        private long start = Long.MIN_VALUE;

        void update(Body body, double ticks, int offset) {
            long base = Math.floorDiv((long)ticks + offset, STEP) * STEP - offset;
            if (base != start) {
                if (base == start + STEP) from.set(to);
                else body.sample(base / TICKS_PER_YEAR, from);
                body.sample((base + STEP/2) / TICKS_PER_YEAR, middle);
                body.sample((base + STEP) / TICKS_PER_YEAR, to);
                start = base;
            }
            float t = (float)((ticks-base) * (2.0 / STEP) - 1);
            body.position.set(middle).mul(1-t*t).fma(.5f*t*(t-1),from).fma(.5f*t*(t+1),to);
        }
    }

    private static Body[] belts() {
        var random = new SplittableRandom(0x434e43);
        Body[] bodies = new Body[MAIN_COUNT + KUIPER_COUNT];
        for (int i = 0; i < bodies.length; i++) {
            boolean ice = i >= MAIN_COUNT;
            double a;
            if (ice) {
                // Sample part of the belt, with the denser classical population beyond 40 AU.
                a = random.nextDouble() < .66 ? random.nextDouble(40, 44.9) : random.nextDouble(30.5, 40);
            } else {
                do {
                    a = random.nextDouble(2.1, 3.3);
                } while (Math.abs(a - 2.50) < .025 || Math.abs(a - 2.82) < .019 || Math.abs(a - 2.96) < .013);
            }
            double e = ice ? random.nextDouble() * Math.min(.16, Math.min(45-a, a-30)/a)
                           : random.nextDouble(.01, .17);
            double inclination = Math.pow(random.nextDouble(), 2) * (ice ? (a >= 40 ? 5 : 15) : 17);
            double radius = (ice ? 20 : 1) * Math.pow(10, 1.15 * random.nextDouble());
            int color = (random.nextInt(64, 200) << 24) | (ice ? 0x9acaff : 0xffca90);
            bodies[i] = new Body(color, radius, a * Math.sqrt(a), a, e, inclination,
                    random.nextDouble(360), random.nextDouble(360), random.nextDouble(360));
        }
        return bodies;
    }

    static final class Body {
        final int color;
        final float radius;
        final double period, a, e;
        final Vector3f position = new Vector3f();
        private final double phase, px, py, pz, qx, qy, qz;

        Body(int color, double km, double period, double a, double e, double inclination,
             double longitude, double perihelion, double node) {
            this.color = color;
            this.radius = blocks(km);
            this.period = period;
            this.a = a;
            this.e = e;
            phase = Math.toRadians(longitude - perihelion);
            double w = Math.toRadians(perihelion-node), n = Math.toRadians(node), i = Math.toRadians(inclination);
            double cw = Math.cos(w), sw = Math.sin(w), cn = Math.cos(n), sn = Math.sin(n);
            double ci = Math.cos(i), si = Math.sin(i);
            double major = a * BLOCKS_PER_AU, minor = major * Math.sqrt(1-e*e);
            // Ecliptic (X, Y, Z) -> world (X, Z, -Y), with the Sun at a focus.
            px = major * (cw*cn - sw*sn*ci);
            py = major * sw*si;
            pz = -major * (cw*sn + sw*cn*ci);
            qx = minor * (-sw*cn - cw*sn*ci);
            qy = minor * cw*si;
            qz = -minor * (-sw*sn + cw*cn*ci);
        }

        void advance(double years) { sample(years, position); }

        void sample(double years, Vector3f out) {
            double mean = phase + TAU * ((years % period) / period);
            double angle = mean + e*Math.sin(mean);
            for (int i=0; i<3; i++) {
                angle -= (angle - e*Math.sin(angle) - mean) / (1 - e*Math.cos(angle));
            }
            point(angle, out);
        }

        void point(double angle, Vector3f out) {
            double u = Math.cos(angle)-e, v = Math.sin(angle);
            out.set((float)(px*u + qx*v), (float)(py*u + qy*v), (float)(pz*u + qz*v));
        }
    }
}
