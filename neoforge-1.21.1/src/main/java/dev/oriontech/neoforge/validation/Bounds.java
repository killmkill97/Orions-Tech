package dev.oriontech.neoforge.validation;

/** Inclusive integer bounds. All transforms fail on overflow. */
public record Bounds(int x0, int y0, int z0, int x1, int y1, int z1) {
    public Bounds {
        if (x1 < x0 || y1 < y0 || z1 < z0) throw new IllegalArgumentException("Empty bounds");
    }

    public boolean contains(int x, int y, int z) {
        return x >= x0 && x <= x1 && y >= y0 && y <= y1 && z >= z0 && z <= z1;
    }

    public boolean intersects(Bounds b) {
        return x0 <= b.x1 && x1 >= b.x0 && y0 <= b.y1 && y1 >= b.y0 && z0 <= b.z1 && z1 >= b.z0;
    }

    public Bounds union(Bounds b) {
        return new Bounds(Math.min(x0,b.x0), Math.min(y0,b.y0), Math.min(z0,b.z0),
                Math.max(x1,b.x1), Math.max(y1,b.y1), Math.max(z1,b.z1));
    }

    public Bounds move(int x, int y, int z) {
        return new Bounds(Math.addExact(x0,x), Math.addExact(y0,y), Math.addExact(z0,z),
                Math.addExact(x1,x), Math.addExact(y1,y), Math.addExact(z1,z));
    }
}
