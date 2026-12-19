package dev.oriontech.neoforge.validation;

import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;

public final class Shapes {
    private Shapes() {}

    public interface Test { boolean at(int x, int y, int z); }
    public static Shape formula(Bounds bounds, Test test) {
        Objects.requireNonNull(bounds);
        Objects.requireNonNull(test);
        return new Shape() {
            public Bounds bounds() { return bounds; }
            public boolean contains(int x, int y, int z) { return bounds.contains(x,y,z) && test.at(x,y,z); }
        };
    }

    public static Shape box(Bounds bounds) {
        return new Shape() {
            public Bounds bounds() { return bounds; }
            public boolean contains(int x,int y,int z) { return bounds.contains(x,y,z); }
            public int row(int x,int y,int z) {
                return y < bounds.y0() || y > bounds.y1() || z < bounds.z0() || z > bounds.z1()
                        ? 0 : Shape.interval(x,bounds.x0(),bounds.x1());
            }
        };
    }

    public static Shape sphere(int radius) { return radial(radius, -1); }
    public static Shape shell(int radius, int thickness) {
        if (thickness <= 0 || thickness > radius) throw new IllegalArgumentException("shell thickness");
        return radial(radius, radius-thickness);
    }

    private static Shape radial(int radius, int inner) {
        if (radius < 0 || radius > 30_000_000) throw new IllegalArgumentException("radius");
        long outer2 = square(radius), inner2 = inner < 0 ? -1 : square(inner);
        Bounds bounds = new Bounds(-radius,-radius,-radius,radius,radius,radius);
        return new Shape() {
            public Bounds bounds() { return bounds; }
            public boolean mayTouch(Bounds q) {
                if(!bounds.intersects(q)) return false;
                long nearest = near(q.x0(),q.x1()) + near(q.y0(),q.y1()) + near(q.z0(),q.z1());
                long farthest = far(q.x0(),q.x1()) + far(q.y0(),q.y1()) + far(q.z0(),q.z1());
                return nearest <= outer2 && farthest > inner2;
            }
            private long near(int lo,int hi) { return lo>0 ? square(lo) : hi<0 ? square(hi) : 0; }
            private long far(int lo,int hi) {
                long end=Math.min(radius,Math.max(Math.abs((long)lo),Math.abs((long)hi)));
                return end*end;
            }
            public boolean contains(int x,int y,int z) {
                if (!bounds.contains(x,y,z)) return false;
                long d = square(x)+square(y)+square(z);
                return inner2 < d && d <= outer2;
            }
            public int row(int x,int y,int z) {
                if (Math.abs((long)y)>radius || Math.abs((long)z)>radius) return 0;
                long d = square(y)+square(z);
                return diskRow(x,outer2-d) & ~diskRow(x,inner2-d);
            }
            private int diskRow(int x,long remainder) {
                if (remainder < 0) return 0;
                long h = (long)Math.sqrt(remainder);
                return Shape.interval(x,-h,h);
            }
        };
    }
    private static long square(int n) { return (long)n*n; }

    public static Shape cylinder(int radius, int bottom, int top) {
        if (radius < 0 || radius > 30_000_000) throw new IllegalArgumentException("radius");
        return formula(new Bounds(-radius,bottom,-radius,radius,top,radius),
                (x,y,z) -> square(x)+square(z) <= square(radius));
    }

    /** Arc sweeps counterclockwise from +X towards +Z, angles in radians, endpoints inclusive. */
    public static Shape arc(int major, int minor, double start, double sweep) {
        if (major < 0 || minor < 0 || !Double.isFinite(start) || !(sweep >= 0 && sweep <= Math.TAU))
            throw new IllegalArgumentException("arc");
        int r = Math.addExact(major,minor);
        if (r > 30_000_000) throw new IllegalArgumentException("radius");
        double origin = start % Math.TAU;
        return formula(new Bounds(-r,-minor,-r,r,minor,r), (x,y,z) -> {
            // (rho²+y²+R²-r²) <= 2R*rho. Compare positive squares exactly as unsigned 128 bits.
            long rho = square(x)+square(z);
            long lhs = rho+square(y)+square(major)-square(minor);
            long factor = 4L*square(major);
            if (lhs > 0) {
                long hi = Math.multiplyHigh(lhs,lhs), rhsHi = Math.multiplyHigh(factor,rho);
                if (hi > rhsHi || (hi == rhsHi && Long.compareUnsigned(lhs*lhs,factor*rho)>0)) return false;
            }
            if (sweep == Math.TAU || rho == 0) return true;
            double angle = (Math.atan2(z,x)-origin) % Math.TAU;
            return (angle < 0 ? angle+Math.TAU : angle) <= sweep;
        });
    }

    public static Shape torus(int major,int minor) { return arc(major,minor,0,Math.TAU); }

    /** Layers ordered bottom to top, rows ordered by increasing Z. */
    public static Shape pattern(List<List<String>> layers, char symbol) {
        var grid = layers.stream().map(List::copyOf).toList();
        int h=grid.size(), d=grid.getFirst().size(), w=grid.getFirst().getFirst().length();
        for (var layer : grid) {
            if (layer.size()!=d || layer.stream().anyMatch(row -> row.length()!=w))
                throw new IllegalArgumentException("Ragged pattern");
        }
        return formula(new Bounds(0,0,0,w-1,h-1,d-1), (x,y,z) -> grid.get(y).get(z).charAt(x)==symbol);
    }

    public enum Op { UNION, INTERSECT, SUBTRACT }
    public static Shape combine(Shape a, Op op, Shape b) {
        Bounds bound = op == Op.UNION ? a.bounds().union(b.bounds()) : a.bounds();
        return new Shape() {
            public Bounds bounds() { return bound; }
            public boolean mayTouch(Bounds q) {
                return switch(op) {
                    case UNION -> a.mayTouch(q) || b.mayTouch(q);
                    case INTERSECT -> a.mayTouch(q) && b.mayTouch(q);
                    case SUBTRACT -> a.mayTouch(q);
                };
            }
            public boolean contains(int x,int y,int z) {
                return switch (op) {
                    case UNION -> a.contains(x,y,z) || b.contains(x,y,z);
                    case INTERSECT -> a.contains(x,y,z) && b.contains(x,y,z);
                    case SUBTRACT -> a.contains(x,y,z) && !b.contains(x,y,z);
                };
            }
            public int row(int x,int y,int z) {
                int l=a.row(x,y,z);
                if (op!=Op.UNION && l==0) return 0;
                int r=b.row(x,y,z);
                return switch(op) { case UNION -> l|r; case INTERSECT -> l&r; case SUBTRACT -> l&~r; };
            }
        };
    }

    public static Shape move(Shape shape,int dx,int dy,int dz) {
        Bounds b=shape.bounds().move(dx,dy,dz);
        return new Shape() {
            public Bounds bounds() { return b; }
            public boolean contains(int x,int y,int z) { return b.contains(x,y,z) && shape.contains(x-dx,y-dy,z-dz); }
            public int row(int x,int y,int z) {
                if(y<b.y0() || y>b.y1() || z<b.z0() || z>b.z1() || (long)x+15<b.x0() || x>b.x1()) return 0;
                long start=(long)x-dx;
                if(start<Integer.MIN_VALUE) return Shape.super.row(x,y,z);
                return shape.row((int)start,y-dy,z-dz);
            }
            public boolean mayTouch(Bounds q) {
                if(!b.intersects(q)) return false;
                return shape.mayTouch(new Bounds(Math.max(b.x0(),q.x0())-dx,Math.max(b.y0(),q.y0())-dy,
                        Math.max(b.z0(),q.z0())-dz,Math.min(b.x1(),q.x1())-dx,Math.min(b.y1(),q.y1())-dy,Math.min(b.z1(),q.z1())-dz));
            }
        };
    }

    /** Signed permutation of axes: (3,2,-1) maps a local (x,y,z) to (z,y,-x). */
    public static Shape orient(Shape shape,int a,int b,int c) {
        int[] axes={a,b,c}, lo=new int[3],hi=new int[3],inverse=new int[3];
        Bounds base=shape.bounds();
        int[] min={base.x0(),base.y0(),base.z0()},max={base.x1(),base.y1(),base.z1()};
        for (int i=0;i<3;i++) {
            int axis=axes[i], j=Math.abs(axis)-1;
            if (j<0 || j>2 || inverse[j]!=0) throw new IllegalArgumentException("axis");
            inverse[j]=axis>0 ? i+1 : -i-1;
            lo[i]=axis>0 ? min[j] : Math.negateExact(max[j]);
            hi[i]=axis>0 ? max[j] : Math.negateExact(min[j]);
        }
        return formula(new Bounds(lo[0],lo[1],lo[2],hi[0],hi[1],hi[2]),
                (x,y,z) -> shape.contains(axis(inverse[0],x,y,z),axis(inverse[1],x,y,z),axis(inverse[2],x,y,z)));
    }
    private static int axis(int axis,int x,int y,int z) {
        return switch (axis) { case 1 -> x; case -1 -> -x; case 2 -> y; case -2 -> -y; case 3 -> z; default -> -z; };
    }

    /** Independent copies on a regular grid, with arbitrary gaps between cells. */
    public static Shape grid(Shape tile,int nx,int ny,int nz,int sx,int sy,int sz) {
        Bounds b=tile.bounds();
        int[] n={nx,ny,nz},s={sx,sy,sz};
        long[] extent={(long)b.x1()-b.x0()+1,(long)b.y1()-b.y0()+1,(long)b.z1()-b.z0()+1};
        for(int i=0;i<3;i++) if(n[i]<1 || s[i]<extent[i]) throw new IllegalArgumentException("grid stride/count");
        Bounds end=b.move(Math.multiplyExact(nx-1,sx),Math.multiplyExact(ny-1,sy),Math.multiplyExact(nz-1,sz));
        return formula(b.union(end),(x,y,z) -> tile.contains(
                b.x0()+(int)(((long)x-b.x0())%sx),b.y0()+(int)(((long)y-b.y0())%sy),b.z0()+(int)(((long)z-b.z0())%sz)));
    }

    public static Shape recurse(Shape seed,int depth,UnaryOperator<Shape> step) {
        if(depth<0 || depth>24) throw new IllegalArgumentException("recursion depth");
        Shape result=seed;
        for(int i=0;i<depth;i++) result=Objects.requireNonNull(step.apply(result));
        return result;
    }
}
