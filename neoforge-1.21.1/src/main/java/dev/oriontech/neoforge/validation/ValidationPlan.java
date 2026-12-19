package dev.oriontech.neoforge.validation;

import java.util.List;
import java.util.Objects;
import net.minecraft.world.level.block.state.BlockState;

/** Ordered overlays. The last matching layer wins. A null rule carves a hole.
 * Rules return -2 for unknown, -1 for mismatch, 0 for a regular match, or a 1-based counter index.
 * The BE projection is provided by a registered read-only adapter. */
public final class ValidationPlan {
    public interface Rule { int classify(BlockState state, long entityValue); }
    public record Layer(Shape shape, Rule rule, boolean needsEntity) {
        public Layer { Objects.requireNonNull(shape); }
    }
    public record Limit(long min,long max,boolean positions) {
        public Limit(long min,long max) { this(min,max,false); }
        public Limit { if (min<0 || max<min) throw new IllegalArgumentException("count bounds"); }
        public boolean accepts(long count) { return count>=min && count<=max; }
    }
    final Layer[] layers;
    final Limit[] limits;
    final Bounds bounds;
    final boolean hasPositions;
    public final String version;
    private it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<SectionCover> covers;
    synchronized SectionCover cover(int ax,int ay,int az,Bounds world) {
        long cols=(long)((world.x1()>>4)-(world.x0()>>4)+1)*((world.z1()>>4)-(world.z0()>>4)+1);
        int height=(world.y1()>>4)-(world.y0()>>4)+1;
        if(cols<64 || cols>65536L/height) return null;
        // Packed relative X/Z sections use 22 signed bits.
        if(bounds.x0() < -33_554_432 || bounds.z0() < -33_554_432 ||
                bounds.x1()>33_554_416 || bounds.z1()>33_554_416) return null;
        int key=(ax<<8)|(ay<<4)|az;
        if(covers==null) covers=new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>(2);
        var found=covers.get(key);
        if(found!=null || covers.size()>=4) return found;
        var cover=new SectionCover(bounds,ax,ay,az);
        covers.put(key,cover);
        return cover;
    }
    public ValidationPlan(String version,List<Layer> layers,List<Limit> limits) {
        this.version=Objects.requireNonNull(version);
        if(layers.isEmpty()) throw new IllegalArgumentException("Missing validation layers");
        this.layers=layers.toArray(Layer[]::new);
        this.limits=limits.toArray(Limit[]::new);
        this.hasPositions=limits.stream().anyMatch(Limit::positions);
        Bounds b=this.layers[0].shape.bounds();
        for (Layer layer:this.layers) b=b.union(layer.shape.bounds());
        bounds=b;
    }
    Layer layer(int x,int y,int z) {
        for(int i=layers.length-1;i>=0;i--) if(layers[i].shape.contains(x,y,z)) return layers[i];
        return null;
    }
    int row(int x,int y,int z) {
        int bits=0;
        for(Layer layer:layers) {
            int part=layer.shape.row(x,y,z);
            bits=layer.rule==null ? bits & ~part : bits | part;
        }
        return bits;
    }
}
