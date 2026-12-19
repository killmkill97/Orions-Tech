package dev.oriontech.neoforge.validation;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.world.level.ChunkPos;

/** Load/restore index only. Large bounds are stored once in a balanced AABB hierarchy. */
final class WatchCatalog {
    interface Entry { Bounds bounds(); }
    private final Long2ObjectOpenHashMap<List<Entry>> columns=new Long2ObjectOpenHashMap<>();
    private final List<Entry> large=new ArrayList<>();
    private Node root;
    private boolean rebuild;

    void update(Entry entry,boolean add) {
        Bounds b=entry.bounds();
        int x0=b.x0()>>4,x1=b.x1()>>4,z0=b.z0()>>4,z1=b.z1()>>4;
        if ((long)(x1-x0+1)*(z1-z0+1)>64) {
            if (add) large.add(entry); else large.remove(entry);
            root=null;
            rebuild=true;
            return;
        }
        for(int x=x0;x<=x1;x++) for(int z=z0;z<=z1;z++) {
            long key=ChunkPos.asLong(x,z);
            if(add) columns.computeIfAbsent(key,unused -> new ArrayList<>(1)).add(entry);
            else {
                List<Entry> bucket=columns.get(key);
                bucket.remove(entry);
                if(bucket.isEmpty()) columns.remove(key);
            }
        }
    }

    void query(int x,int z,Consumer<Entry> hit) {
        List<Entry> bucket=columns.get(ChunkPos.asLong(x,z));
        if(bucket!=null) bucket.forEach(hit);
        if(rebuild) { root=large.isEmpty()?null:build(new ArrayList<>(large)); rebuild=false; }
        if(root!=null) root.query(x,z,hit);
    }

    private record Node(Bounds bounds, Entry leaf, Node left, Node right) {
        void query(int x,int z,Consumer<Entry> hit) {
            if(x<(bounds.x0()>>4)||x>(bounds.x1()>>4)||z<(bounds.z0()>>4)||z>(bounds.z1()>>4)) return;
            if(leaf!=null) hit.accept(leaf);
            else { left.query(x,z,hit); right.query(x,z,hit); }
        }
    }

    private static Node build(List<Entry> entries) {
        Bounds b=entries.getFirst().bounds();
        if(entries.size()==1) return new Node(b,entries.getFirst(),null,null);
        for(Entry e:entries) b=b.union(e.bounds());
        boolean byX=(long)b.x1()-b.x0()>=(long)b.z1()-b.z0();
        entries.sort(Comparator.comparingLong(e -> byX ? (long)e.bounds().x0()+e.bounds().x1()
                : (long)e.bounds().z0()+e.bounds().z1()));
        int mid=entries.size()/2;
        return new Node(b,null,build(entries.subList(0,mid)),build(entries.subList(mid,entries.size())));
    }
}
