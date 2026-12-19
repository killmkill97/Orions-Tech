package dev.spacedcore.space.generation;

/** Lightweight deterministic value noise shared by dynamic planet caves. */
final class PlanetNoise {
    private PlanetNoise() {
    }

    static double value2D(long seed, double x, double z) {
        int x0 = fastFloor(x);
        int z0 = fastFloor(z);
        double tx = smooth(x - x0);
        double tz = smooth(z - z0);
        double n00 = signed(hash(seed, x0, 0, z0));
        double n10 = signed(hash(seed, x0 + 1, 0, z0));
        double n01 = signed(hash(seed, x0, 0, z0 + 1));
        double n11 = signed(hash(seed, x0 + 1, 0, z0 + 1));
        return lerp(lerp(n00, n10, tx), lerp(n01, n11, tx), tz);
    }

    static double value3D(long seed, double x, double y, double z) {
        int x0 = fastFloor(x);
        int y0 = fastFloor(y);
        int z0 = fastFloor(z);
        double tx = smooth(x - x0);
        double ty = smooth(y - y0);
        double tz = smooth(z - z0);

        double x00 = lerp(signed(hash(seed, x0, y0, z0)), signed(hash(seed, x0 + 1, y0, z0)), tx);
        double x10 = lerp(signed(hash(seed, x0, y0 + 1, z0)), signed(hash(seed, x0 + 1, y0 + 1, z0)), tx);
        double x01 = lerp(signed(hash(seed, x0, y0, z0 + 1)), signed(hash(seed, x0 + 1, y0, z0 + 1)), tx);
        double x11 = lerp(signed(hash(seed, x0, y0 + 1, z0 + 1)), signed(hash(seed, x0 + 1, y0 + 1, z0 + 1)), tx);
        return lerp(lerp(x00, x10, ty), lerp(x01, x11, ty), tz);
    }

    static double fractal3D(
            long seed,
            double x,
            double y,
            double z,
            double horizontalScale,
            double verticalScale,
            int octaves
    ) {
        double total = 0.0D;
        double amplitude = 1.0D;
        double amplitudeSum = 0.0D;
        double frequency = 1.0D;
        for (int octave = 0; octave < Math.max(1, octaves); octave++) {
            total += value3D(
                    seed + octave * 0x9E3779B97F4A7C15L,
                    x / horizontalScale * frequency,
                    y / verticalScale * frequency,
                    z / horizontalScale * frequency
            ) * amplitude;
            amplitudeSum += amplitude;
            amplitude *= 0.5D;
            frequency *= 2.0D;
        }
        return total / amplitudeSum;
    }

    static double unit(long seed, int x, int y, int z) {
        return (hash(seed, x, y, z) >>> 11) * 0x1.0p-53;
    }

    private static long hash(long seed, int x, int y, int z) {
        return mix64(seed
                ^ (long) x * 0x632BE59BD9B4E019L
                ^ (long) y * 0x85157AF5D66D3E21L
                ^ (long) z * 0x9E3779B97F4A7C15L);
    }

    private static long mix64(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    private static double signed(long hash) {
        return (hash >>> 11) * 0x1.0p-52 - 1.0D;
    }

    private static double smooth(double value) {
        return value * value * (3.0D - 2.0D * value);
    }

    private static double lerp(double from, double to, double delta) {
        return from + (to - from) * delta;
    }

    private static int fastFloor(double value) {
        int integer = (int) value;
        return value < integer ? integer - 1 : integer;
    }
}
