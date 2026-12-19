package dev.oriontech.neoforge.rash;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Pure world-coordinate sampler: no level, chunk lookups, mutable random or cross-chunk writes. */
public final class RashTerrain {
    public enum Zone { CITY, FRACTAL, DIAMOND, INTERSECTION, MOLTEN, GRID, AXES, LAYERS,
        INVERTED, SLICED, REPETITION, STAIRS, VOIDS, WATER_WALL, GEOMETRIC }
    private static final Zone[] ZONES = Zone.values();
    static final BlockState AIR=Blocks.AIR.defaultBlockState(), STONE=Blocks.STONE.defaultBlockState(),
        CONCRETE=Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState(), DARK=Blocks.GRAY_CONCRETE.defaultBlockState(),
        BLACK=Blocks.BLACK_CONCRETE.defaultBlockState(), GLASS=Blocks.GLASS.defaultBlockState();
    private final long seed;
    private final RashSettings settings;
    private final int[] weights=new int[ZONES.length];
    private final int totalWeight;
    public RashTerrain(long seed, RashSettings settings) {
        this.seed=seed;this.settings=settings;int total=0;
        for(var zone:ZONES){int weight=Math.max(0,settings.zoneWeights().getOrDefault(zone.name().toLowerCase(java.util.Locale.ROOT),1));weights[zone.ordinal()]=weight;total+=weight;}
        totalWeight=total;
    }
    private Zone select(long h){
        if(totalWeight==0)return Zone.GRID;
        int roll=(int)Math.floorMod(h,totalWeight);
        for(var zone:ZONES){roll-=weights[zone.ordinal()];if(roll<0)return zone;}
        return Zone.GRID;
    }
    public static long hash(long seed, int x, int z) {
        long h=seed ^ (x*0x9E3779B97F4A7C15L) ^ (z*0xC2B2AE3D27D4EB4FL);
        h=(h^(h>>>30))*0xBF58476D1CE4E5B9L;h=(h^(h>>>27))*0x94D049BB133111EBL;return h^(h>>>31);
    }
    private static double unit(long h) { return (h>>>11)*0x1.0p-53; }
    private double noise(double x, double z, int scale, long salt) {
        int a=(int)Math.floor(x/scale),b=(int)Math.floor(z/scale);
        double u=x/scale-a,v=z/scale-b;u=u*u*(3-2*u);v=v*v*(3-2*v);
        double n00=unit(hash(seed^salt,a,b)),n10=unit(hash(seed^salt,a+1,b));
        double n01=unit(hash(seed^salt,a,b+1)),n11=unit(hash(seed^salt,a+1,b+1));
        return (n00+(n10-n00)*u)*(1-v)+(n01+(n11-n01)*u)*v;
    }
    public record Region(int x,int z,Zone zone) {}
    /** Jittered Voronoi cells give irregular, deliberately abrupt regional boundaries. */
    public Region region(int x,int z) {
        int size=settings.regionSize(),gx=Math.floorDiv(x,size),gz=Math.floorDiv(z,size),rx=0,rz=0;
        double best=Double.POSITIVE_INFINITY;
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
            int a=gx+dx,b=gz+dz;long h=hash(seed,a,b);
            double cx=(a+.25+.5*unit(h))*size,cz=(b+.25+.5*unit(Long.rotateLeft(h,23)))*size;
            double d=(x-cx)*(x-cx)+(z-cz)*(z-cz);
            if(d<best){best=d;rx=a;rz=b;}
        }
        return new Region(rx,rz,select(hash(seed^0x52415348L,rx,rz)));
    }
    /** Expensive 2-D noise and region selection happen once per column, never once per voxel. */
    public Column column(int x,int z) {
        return new Column(x,z,region(x,z),64+(int)(noise(x,z,80,13)*42+noise(x,z,23,97)*10));
    }
    public final class Column {
        public final int x,z,natural;
        public final Region region;
        final int u,v,cx,cz;
        final long landmark;
        final boolean waterEdge;
        final double radius,riverDistance;
        final int ground;
        Column(int x,int z,Region region,int natural) {
            this.x=x;this.z=z;this.region=region;this.natural=natural;
            int s=settings.spacing();u=Math.floorMod(x,s)-s/2;v=Math.floorMod(z,s)-s/2;
            cx=Math.floorDiv(x,s);cz=Math.floorDiv(z,s);landmark=hash(seed,cx,cz);
            waterEdge=region.zone()==Zone.WATER_WALL&&(
                RashTerrain.this.region(x-1,z).zone()!=Zone.WATER_WALL||RashTerrain.this.region(x+1,z).zone()!=Zone.WATER_WALL||
                RashTerrain.this.region(x,z-1).zone()!=Zone.WATER_WALL||RashTerrain.this.region(x,z+1).zone()!=Zone.WATER_WALL);
            radius=region.zone()==Zone.INVERTED?Math.sqrt(u*u+v*v):0;
            double river=region.zone()==Zone.MOLTEN?z-36*Math.sin(x/91.0)-18*Math.sin(x/37.0):0;
            riverDistance=Math.abs(river-Math.rint(river/160)*160);
            ground=switch(region.zone()) {
                case CITY,GRID,REPETITION,STAIRS,AXES,WATER_WALL,DIAMOND,FRACTAL,INTERSECTION ->64;
                case MOLTEN ->76;
                case LAYERS ->-48;
                case SLICED ->natural+36;
                case VOIDS ->natural+64;
                case GEOMETRIC -> {
                    double t=Math.floorMod(x,settings.regionSize())/(double)(settings.regionSize()-1);
                    yield (int)Math.round(natural*(1-t)+(64+Math.floorDiv(natural-64,20)*20)*t);
                }
                default ->natural;
            };
        }
        public BlockState at(int y) {
            if(y< -64||y>=320)return AIR;
            if(y== -64)return Blocks.BEDROCK.defaultBlockState();
            BlockState feature=RashLandmarks.at(this,y,settings);
            if(feature!=null)return feature;
            if(y>ground)return AIR;
            if(y<ground-3)return STONE;
            if(region.zone()==Zone.CITY||region.zone()==Zone.GRID||region.zone()==Zone.REPETITION)return CONCRETE;
            if(region.zone()==Zone.GEOMETRIC&&Math.floorMod(x,settings.regionSize())>settings.regionSize()/2)return CONCRETE;
            return y==ground?Blocks.GRASS_BLOCK.defaultBlockState():Blocks.DIRT.defaultBlockState();
        }
    }
}
