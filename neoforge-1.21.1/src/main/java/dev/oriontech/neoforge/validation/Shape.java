package dev.oriontech.neoforge.validation;

/** Coordinates are local to the controller. A row is sixteen cells in increasing X. */
public interface Shape {
    Bounds bounds();
    boolean contains(int x, int y, int z);

    /** False is proof that this entire region can be skipped. */
    default boolean mayTouch(Bounds region) { return bounds().intersects(region); }

    default int row(int x, int y, int z) {
        Bounds b = bounds();
        if (y < b.y0() || y > b.y1() || z < b.z0() || z > b.z1()) return 0;
        int result = 0;
        for (int i = 0; i < 16; i++) {
            long cell = (long)x + i;
            if (cell >= b.x0() && cell <= b.x1() && contains((int)cell, y, z)) result |= 1 << i;
        }
        return result;
    }

    static int interval(int start, long lo, long hi) {
        long left = Math.max(0L, lo - start), right = Math.min(15L, hi - start);
        return left > right ? 0 : (0xffff << (int)left) & (0xffff >>> (15 - (int)right));
    }
}
