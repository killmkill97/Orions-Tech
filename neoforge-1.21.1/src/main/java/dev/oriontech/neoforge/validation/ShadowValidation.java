package dev.oriontech.neoforge.validation;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.IdentityHashMap;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Server-thread-only section validation. Controllers decide how to use a verified result. */
@EventBusSubscriber(modid="orionstech")
public final class ShadowValidation {
    public enum State { SCANNING, VALID, INVALID, UNKNOWN, REMOVED }
    public static final boolean DISABLED=Boolean.getBoolean("orionstech.validation.disabled")
            || !WatchedSection.class.isAssignableFrom(LevelChunkSection.class)
            || !LoadedChunkAccess.class.isAssignableFrom(LevelChunk.class);
    /** Must be pure, including when the live BE is absent. Use entityChanged after changing projected fields. */
    public interface EntityProjection { long read(BlockEntity entity); }

    private static final Map<ServerLevel, Dimension> LEVELS=new IdentityHashMap<>();
    interface Job {
        boolean runSlice();
        default boolean repair() { return false; }
    }
    private static final class ServerQueue {
        final ObjectLinkedOpenHashSet<Job> baselines=new ObjectLinkedOpenHashSet<>(),repairs=new ObjectLinkedOpenHashSet<>();
        int turn;
        boolean isEmpty() { return baselines.isEmpty() && repairs.isEmpty(); }
        void add(Job job) {
            if(job.repair()) { baselines.remove(job); repairs.add(job); }
            else { repairs.remove(job); baselines.add(job); }
        }
        void remove(Job job) { baselines.remove(job); repairs.remove(job); }
        Job next() {
            if(repairs.isEmpty()) return baselines.removeFirst();
            if(baselines.isEmpty()) return repairs.removeFirst();
            return (++turn&3)==0 ? baselines.removeFirst() : repairs.removeFirst();
        }
    }
    private static final Map<MinecraftServer, ServerQueue> READY=new IdentityHashMap<>();
    static void submit(MinecraftServer server,Job job) {
        READY.computeIfAbsent(server,unused -> new ServerQueue()).add(job);
    }
    static void cancel(MinecraftServer server,Job job) {
        var jobs=READY.get(server);
        if(jobs!=null) {
            jobs.remove(job);
            if(jobs.isEmpty()) READY.remove(server);
        }
    }
    private ShadowValidation() {}

    private static final class Dimension {
        final WatchCatalog catalog=new WatchCatalog();
        final Long2ObjectOpenHashMap<Handle> handles=new Long2ObjectOpenHashMap<>();
    }

    /** Call on placement or restored controller activation; close on actual removal. Reinstall retires the old generation. */
    public static Handle install(ServerLevel level,BlockPos anchor,UUID installation,ValidationPlan plan,EntityProjection projection) {
        return install(level,anchor,installation,plan,projection,null);
    }
    private static Handle install(ServerLevel level,BlockPos anchor,UUID installation,ValidationPlan plan,EntityProjection projection,Handle owner) {
        if(!level.getServer().isSameThread()) throw new IllegalStateException("Server thread required");
        Bounds world=plan.bounds.move(anchor.getX(),anchor.getY(),anchor.getZ());
        if(world.y0()<level.getMinBuildHeight() || world.y1()>=level.getMaxBuildHeight()
                || world.x0() < -30_000_000 || world.x1() >= 30_000_000 || world.z0() < -30_000_000 || world.z1() >= 30_000_000)
            throw new IllegalArgumentException("Structure exceeds world bounds");
        if(DISABLED) {
            Handle inactive=new Handle(level,new Dimension(),anchor.immutable(),installation,plan,projection,world);
            inactive.failed=true;
            return inactive;
        }
        Dimension dim=LEVELS.computeIfAbsent(level,unused -> new Dimension());
        if(projection==null) for(var layer:plan.layers)
            if(layer.needsEntity()) throw new IllegalArgumentException("BE rule requires a projection");
        Handle old=owner==null ? dim.handles.get(anchor.asLong()) : null;
        if(old!=null) old.close();
        Handle handle=new Handle(level,dim,anchor.immutable(),installation,plan,projection,world);
        if(owner==null) dim.handles.put(anchor.asLong(),handle);
        else {
            if(owner.removed) throw new IllegalStateException("Removed installation");
            if(owner.parts==null) owner.parts=new ArrayList<>();
            owner.parts.add(handle);
        }
        dim.catalog.update(handle,true);
        handle.wake();
        return handle;
    }

    /** The BE adapter calls this for structure-relevant data changes even when BlockState stays the same. */
    public static void entityChanged(LevelChunk chunk,BlockPos pos) {
        if(DISABLED || chunk.isOutsideBuildHeight(pos)) return;
        SectionWatch watch=((WatchedSection)chunk.getSection(chunk.getSectionIndex(pos.getY()))).orionstech$watch();
        if(watch!=null) watch.changed(pos.getX()&15,pos.getY()&15,pos.getZ()&15,true);
    }

    /** Before a main-thread editor replaces a palette in place, invalidate the watched sections it owns.
     * The editor must complete its synchronous write before yielding to the scheduler. */
    public static void bulkChanged(LevelChunk chunk,int minY,int maxY) {
        if(DISABLED) return;
        for(int sy=Math.max(chunk.getMinSection(),minY>>4);sy<Math.min(chunk.getMaxSection(),(maxY>>4)+1);sy++) {
            var field=(WatchedSection)chunk.getSection(chunk.getSectionIndexFromSectionY(sy));
            SectionWatch watch=field.orionstech$watch();
            if(watch!=null) watch.invalidate();
        }
    }

    /** For a server-thread editor swapping section objects. Call before and after its synchronous transaction. */
    public static void sectionReplacement(LevelChunk chunk,boolean finished) {
        if(DISABLED || !(chunk.getLevel() instanceof ServerLevel level)) return;
        if(!level.getServer().isSameThread()) throw new IllegalStateException("Section replacement must commit on server thread");
        Dimension dim=LEVELS.get(level);
        if(dim!=null) dim.catalog.query(chunk.getPos().x,chunk.getPos().z,e -> ((Handle)e).availability(chunk,finished));
        dev.oriontech.neoforge.laser.LaserNetwork.chunkChanged(level,chunk.getPos().toLong());
    }

    @SubscribeEvent public static void load(ChunkEvent.Load event) { availability(event,true); }
    @SubscribeEvent public static void unload(ChunkEvent.Unload event) { availability(event,false); }
    private static void availability(ChunkEvent event,boolean loaded) {
        if(!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) return;
        Dimension dim=LEVELS.get(level);
        if(dim==null) return;
        int x=chunk.getPos().x,z=chunk.getPos().z;
        dim.catalog.query(x,z,e -> ((Handle)e).availability(chunk,loaded));
    }

    @SubscribeEvent public static void unloadLevel(LevelEvent.Unload event) {
        if(!(event.getLevel() instanceof ServerLevel level)) return;
        Dimension dim=LEVELS.remove(level);
        if(dim!=null) for(Handle handle:new ArrayList<>(dim.handles.values())) handle.close();
    }
    @SubscribeEvent public static void stop(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        READY.remove(event.getServer());
    }

    /** Data and tag reload invalidates compiled definitions, including custom KubeJS providers. */
    @SubscribeEvent public static void reload(net.neoforged.neoforge.event.OnDatapackSyncEvent event) {
        if(event.getPlayer()!=null) return;
        for(var level:event.getPlayerList().getServer().getAllLevels()) {
            Dimension dim=LEVELS.get(level);
            if(dim==null) continue;
            for(var handle:new ArrayList<>(dim.handles.values())) handle.expireDefinition();
        }
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        MinecraftServer server=event.getServer();
        var ready=READY.get(server);
        if(ready==null || ready.isEmpty()) return;
        long budget=Math.clamp((50_000_000L-server.getAverageTickTimeNanos())/8,100_000L,2_000_000L);
        drain(server,budget);
    }

    public static void drain(MinecraftServer server,long budgetNanos) {
        if(!server.isSameThread()) throw new IllegalStateException("Server thread required");
        var queue=READY.get(server);
        if(queue==null || budgetNanos<=0) return;
        long start=System.nanoTime();
        while(!queue.isEmpty() && System.nanoTime()-start<budgetNanos) {
            Job job=queue.next();
            if(job.runSlice()) queue.add(job);
        }
    }

    /** Stores only rows with nonzero contributions. A single write reevaluates at most sixteen cells. */
    private static final class Slice {
        final LevelChunk chunk;
        final LevelChunkSection section;
        final int firstRow,endRow,minZ,maxZ;
        Int2ObjectOpenHashMap<int[]> rows;
        it.unimi.dsi.fastutil.shorts.Short2IntOpenHashMap positions;
        BitSet dirty;
        int cursor;
        Slice(LevelChunk chunk,LevelChunkSection section,Bounds bounds,int sectionY) {
            this.chunk=chunk; this.section=section;
            int z=chunk.getPos().z<<4,y=sectionY<<4;
            minZ=Math.max(0,bounds.z0()-z); maxZ=Math.min(15,bounds.z1()-z);
            firstRow=(Math.max(0,bounds.y0()-y)<<4)+minZ;
            endRow=(Math.min(15,bounds.y1()-y)<<4)+maxZ+1;
            cursor=firstRow;
        }
        boolean pending() { return cursor<endRow || dirty!=null; }
        void mark(int row) {
            if(row>=cursor) return;
            if(dirty==null) dirty=new BitSet(256);
            dirty.set(row);
            if(dirty.cardinality()>=64) { cursor=firstRow; dirty=null; }
        }
        int next() {
            if(cursor<endRow) {
                int row=cursor;
                cursor+=(row&15)==maxZ ? 16-maxZ+minZ : 1;
                return row;
            }
            int row=dirty.nextSetBit(0);
            dirty.clear(row);
            if(dirty.isEmpty()) dirty=null;
            return row;
        }
    }

    public static final class Handle implements AutoCloseable,WatchCatalog.Entry,SectionWatch.Subscriber,Job {
        private final ServerLevel level;
        private final Dimension dim;
        private final BlockPos anchor;
        public final UUID installation;
        private final ValidationPlan plan;
        private final Bounds bounds;
        private final EntityProjection projection;
        private final Long2ObjectOpenHashMap<Slice> slices=new Long2ObjectOpenHashMap<>(2);
        private final LongLinkedOpenHashSet work=new LongLinkedOpenHashSet(2);
        // Small bounded hints for reload. A hint never contributes a count until its live palette proves it.
        private final LongLinkedOpenHashSet ordinaryHints=new LongLinkedOpenHashSet(2);
        private long reusedSections;
        private final Long2ObjectLinkedOpenHashMap<LevelChunk> arriving=new Long2ObjectLinkedOpenHashMap<>(1);
        private int arrivalY;
        private final long[] totals;
        private final int[] scratch;
        private final BlockPos.MutableBlockPos pos=new BlockPos.MutableBlockPos();
        private final ArrayDeque<Bounds> regions=new ArrayDeque<>();
        private final SectionCover cover;
        private int coverIndex;
        private CompoundTag lastVerified;
        private boolean failed;
        private Runnable rebuild;
        Runnable shadowChanged;
        /** Called only after a definition reload. Reinstalls a new generation or leaves the result UNKNOWN. */
        public void onDefinitionReload(Runnable action) { rebuild=action; }
        public void expireDefinition() {
            failed=true; work.clear(); ordinaryHints.clear(); lastVerified=null; revision++;
            publish();
            if(parts!=null) for(var part:parts) part.expireDefinition();
            if(rebuild!=null && !removed) {
                try { rebuild.run(); }
                catch(RuntimeException ex) { com.mojang.logging.LogUtils.getLogger().warn("Shadow definition reload failed",ex); }
            }
        }
        private List<ValidationGroup> observers;
        private List<Handle> parts;
        public Handle component(ValidationPlan part,EntityProjection entity) {
            return install(level,anchor,installation,part,entity,this);
        }
        void observe(ValidationGroup group) {
            if(observers==null) observers=new ArrayList<>(1);
            observers.add(group);
        }
        void unobserve(ValidationGroup group) {
            if(observers!=null && observers.remove(group) && observers.isEmpty()) observers=null;
        }
        private void publish() {
            if(shadowChanged!=null) shadowChanged.run();
            if(observers!=null) {
                State current=state();
                for(int i=0;i<observers.size();i++) observers.get(i).publish(current);
            }
        }
        private boolean discovering=true,removed;
        private boolean baselineComplete;
        @Override public boolean repair() { return baselineComplete; }
        private long required,rowsRead,revision;
        private Handle(ServerLevel level,Dimension dim,BlockPos anchor,UUID installation,ValidationPlan plan,
                       EntityProjection projection,Bounds bounds) {
            this.level=level; this.dim=dim; this.anchor=anchor; this.installation=installation;
            this.plan=plan; this.bounds=bounds; this.projection=projection;
            totals=new long[plan.limits.length+2]; scratch=new int[totals.length];
            cover=DISABLED ? null : plan.cover(anchor.getX()&15,anchor.getY()&15,anchor.getZ()&15,bounds);
            regions.push(new Bounds(bounds.x0()>>4,bounds.y0()>>4,bounds.z0()>>4,
                    bounds.x1()>>4,bounds.y1()>>4,bounds.z1()>>4));
        }

        public Bounds bounds() { return bounds; }
        public long rowsRead() { return rowsRead; }
        public long revision() { return revision; }
        public long mismatches() { return totals[0]; }
        public long count(int counter) { return totals[counter+1]; }
        public List<BlockPos> positions(int counter) {
            var found=new ArrayList<BlockPos>();
            for(var entry:slices.long2ObjectEntrySet()) {
                var positions=entry.getValue().positions;
                if(positions==null) continue;
                long key=entry.getLongKey();
                for(var part:positions.short2IntEntrySet()) if(part.getIntValue()==counter+1) {
                    int cell=part.getShortKey();
                    found.add(new BlockPos((SectionPos.x(key)<<4)+(cell&15),(SectionPos.y(key)<<4)+(cell>>8),
                            (SectionPos.z(key)<<4)+((cell>>4)&15)));
                }
            }
            return found;
        }
        public int subscriptions() { return slices.size(); }
        public long confirmedSections() { return required; }
        public long reusedSections() { return reusedSections; }

        /** Last stable outcome is diagnostic on restore; no live references or authority are serialized. */
        public CompoundTag checkpoint() {
            State current=state();
            if(current==State.VALID || current==State.INVALID) {
                CompoundTag tag=new CompoundTag();
                tag.putInt("Schema",1); tag.putString("Dimension",level.dimension().location().toString());
                tag.putLong("Anchor",anchor.asLong()); tag.putUUID("Installation",installation);
                tag.putString("Plan",plan.version); tag.putString("State",current.name());
                tag.putLong("Revision",revision); tag.putLongArray("Counts",totals);
                tag.putLongArray("OrdinarySections",ordinaryHints.toLongArray());
                lastVerified=tag;
            }
            return lastVerified==null ? new CompoundTag() : lastVerified.copy();
        }
        public boolean restore(CompoundTag tag) {
            if(!discovering || tag.getInt("Schema")!=1 || !tag.hasUUID("Installation") ||
                    !installation.equals(tag.getUUID("Installation")) || !plan.version.equals(tag.getString("Plan")) ||
                    !level.dimension().location().toString().equals(tag.getString("Dimension")) ||
                    anchor.asLong()!=tag.getLong("Anchor") || tag.getLongArray("Counts").length!=totals.length) return false;
            lastVerified=tag.copy();
            long[] hints=tag.getLongArray("OrdinarySections");
            for(int i=0;i<Math.min(4096,hints.length);i++) ordinaryHints.add(hints[i]);
            return true;
        }
        public State state() {
            if(removed) return State.REMOVED;
            if(failed) return State.UNKNOWN;
            if(discovering) return State.SCANNING;
            if(!arriving.isEmpty()) return State.UNKNOWN;
            if(required!=slices.size()) return State.UNKNOWN;
            if(!work.isEmpty()) return State.SCANNING;
            if(totals[totals.length-1]!=0) return State.UNKNOWN;
            if(totals[0]!=0) return State.INVALID;
            for(int i=0;i<plan.limits.length;i++) if(!plan.limits[i].accepts(totals[i+1])) return State.INVALID;
            return State.VALID;
        }

        private void wake() {
            submit(level.getServer(),this);
        }
        @Override public boolean runSlice() {
            if(removed || failed) return false;
            try {
                boolean more=advance();
                if(!more && required==slices.size()) baselineComplete=true;
                publish();
                return more;
            }
            catch(RuntimeException ex) { quarantine(ex); return false; }
        }
        private void quarantine(RuntimeException ex) {
            if(!failed) com.mojang.logging.LogUtils.getLogger().error("Shadow plan {} suspended at {}",plan.version,anchor,ex);
            failed=true;
            work.clear();
            publish();
        }
        private boolean advance() {
            if(!arriving.isEmpty()) resumeColumn();
            else if(discovering) discover();
            else if(!work.isEmpty()) {
                long key=work.removeFirstLong();
                Slice slice=slices.get(key);
                boolean reuse=slice.cursor==slice.firstRow && slice.rows==null && ordinaryHints.contains(key)
                        && !slice.section.getStates().maybeHas(state -> !ordinaryState(state));
                if(reuse || slice.cursor==slice.firstRow && slice.rows==null && ordinaryUniform(slice)) {
                    slice.cursor=256;
                    slice.dirty=null;
                    if(reuse) reusedSections++;
                } else checkRow(key,slice,slice.next());
                if(slice.pending()) work.add(key);
                else if(slice.rows==null || slice.rows.isEmpty()) {
                    ordinaryHints.add(key);
                    if(ordinaryHints.size()>4096) ordinaryHints.removeFirstLong();
                } else ordinaryHints.remove(key);
            }
            return discovering || !arriving.isEmpty() || !work.isEmpty();
        }

        /** Palette absence is a proof. A positive maybeHas may be a false positive. */
        private boolean ordinaryUniform(Slice slice) {
            BlockState first=slice.section.getBlockState(0,0,0);
            return ordinaryState(first) && !slice.section.getStates().maybeHas(state -> state!=first);
        }
        private boolean ordinaryState(BlockState first) {
            for(var layer:plan.layers)
                if(layer.rule()!=null && (layer.needsEntity() || layer.rule().classify(first,0)!=0)) return false;
            return true;
        }

        private void discover() {
            if(cover!=null) {
                boolean found;
                long offset;
                synchronized(cover) {
                    if(coverIndex==cover.keys.size() && !cover.pending.isEmpty()) cover.compileOne(plan);
                    found=coverIndex<cover.keys.size();
                    offset=found ? cover.keys.getLong(coverIndex++) : 0;
                    discovering=coverIndex<cover.keys.size() || !cover.pending.isEmpty();
                }
                if(found) {
                    discoverSection((anchor.getX()>>4)+SectionPos.x(offset),(anchor.getY()>>4)+SectionPos.y(offset),
                            (anchor.getZ()>>4)+SectionPos.z(offset));
                }
                return;
            }
            Bounds b=regions.pop();
            int sx=b.x0(),sy=b.y0(),sz=b.z0();
            int dx=b.x1()-sx,dy=b.y1()-sy,dz=b.z1()-sz;
            Bounds local=new Bounds((sx<<4)-anchor.getX(),(sy<<4)-anchor.getY(),(sz<<4)-anchor.getZ(),
                    (b.x1()<<4)+15-anchor.getX(),(b.y1()<<4)+15-anchor.getY(),(b.z1()<<4)+15-anchor.getZ());
            boolean possible=false;
            for(var layer:plan.layers) if(layer.rule()!=null && layer.shape().mayTouch(local)) { possible=true; break; }
            if(possible && (dx!=0 || dy!=0 || dz!=0)) {
                SectionCover.split(regions,b);
            } else if(possible && occupied(sx,sy,sz)) {
                discoverSection(sx,sy,sz);
            }
            discovering=!regions.isEmpty();
        }
        private void discoverSection(int x,int y,int z) {
            required++;
            LevelChunk chunk=level.getChunkSource().getChunkNow(x,z);
            if(chunk!=null && ((LoadedChunkAccess)chunk).orionstech$isLoaded()) attach(chunk,y);
        }
        private boolean occupied(int x,int y,int z) {
            int bx=(x<<4)-anchor.getX(),by=(y<<4)-anchor.getY(),bz=(z<<4)-anchor.getZ();
            for(int row=0;row<256;row++) if(plan.row(bx,by+(row>>4),bz+(row&15))!=0) return true;
            return false;
        }

        private void availability(LevelChunk chunk,boolean loaded) {
            if(removed || failed && loaded) return;
            int x=chunk.getPos().x,z=chunk.getPos().z;
            long column=chunk.getPos().toLong();
            if(loaded) {
                if(arriving.isEmpty() || arriving.firstLongKey()==column && arriving.get(column)!=chunk) arrivalY=bounds.y0()>>4;
                arriving.put(column,chunk);
                wake();
                publish();
                return;
            }
            if(arriving.get(column)==chunk) {
                if(arriving.firstLongKey()==column) arrivalY=bounds.y0()>>4;
                arriving.remove(column);
            }
            for(int y=bounds.y0()>>4;y<=(bounds.y1()>>4);y++) {
                long key=SectionPos.asLong(x,y,z);
                Slice slice=slices.get(key);
                if(slice!=null && slice.chunk==chunk) detach(key,slice);
            }
            publish();
        }
        private void resumeColumn() {
            long key=arriving.firstLongKey();
            LevelChunk chunk=arriving.get(key);
            int y=arrivalY++,x=chunk.getPos().x,z=chunk.getPos().z;
            if(occupied(x,y,z)) attach(chunk,y);
            if(arrivalY>(bounds.y1()>>4)) {
                arriving.remove(key);
                arrivalY=bounds.y0()>>4;
            }
        }

        private void attach(LevelChunk chunk,int y) {
            long key=SectionPos.asLong(chunk.getPos().x,y,chunk.getPos().z);
            Slice old=slices.get(key);
            if(old!=null) { if(old.chunk==chunk) return; detach(key,old); }
            LevelChunkSection section=chunk.getSection(chunk.getSectionIndexFromSectionY(y));
            WatchedSection field=(WatchedSection)section;
            field.subscribe(key,this);
            slices.put(key,new Slice(chunk,section,bounds,y));
            work.add(key);
            revision++;
            wake();
            publish();
        }

        private void detach(long key,Slice slice) {
            WatchedSection field=(WatchedSection)slice.section;
            field.unsubscribe(this);
            work.remove(key);
            slices.remove(key);
            if(slice.rows!=null)
                for(var counts:slice.rows.values()) for(int i=0;i<counts.length;i++) totals[i]-=counts[i];
            revision++;
            publish();
        }

        @Override public void changed(long key,int local,boolean entityOnly) {
            if(removed || failed) return;
            int x=(SectionPos.x(key)<<4)+(local&15)-anchor.getX();
            int y=(SectionPos.y(key)<<4)+(local>>8)-anchor.getY();
            int z=(SectionPos.z(key)<<4)+((local>>4)&15)-anchor.getZ();
            ValidationPlan.Layer layer;
            try { layer=plan.layer(x,y,z); }
            catch(RuntimeException ex) { quarantine(ex); return; }
            if(layer==null || layer.rule()==null || (entityOnly && !layer.needsEntity())) return;
            slices.get(key).mark(local>>4);
            revision++;
            if(work.add(key)) wake();
            publish();
        }

        public void invalidateSection(long key) {
            Slice slice=slices.get(key);
            if(slice!=null) {
                slice.cursor=slice.firstRow; slice.dirty=null;
                revision++;
                if(work.add(key)) wake();
                publish();
            }
        }

        private void checkRow(long key,Slice slice,int row) {
            int wx=SectionPos.x(key)<<4,wy=(SectionPos.y(key)<<4)+(row>>4),wz=(SectionPos.z(key)<<4)+(row&15);
            int x=wx-anchor.getX(),y=wy-anchor.getY(),z=wz-anchor.getZ();
            int mask=plan.row(x,y,z);
            java.util.Arrays.fill(scratch,0);
            boolean any=false;
            while(mask!=0) {
                int dx=Integer.numberOfTrailingZeros(mask);
                mask &= mask-1;
                var layer=plan.layer(x+dx,y,z);
                long be=0;
                if(layer.needsEntity()) be=projection.read(slice.chunk.getBlockEntities().get(pos.set(wx+dx,wy,wz)));
                int value=layer.rule().classify(slice.section.getBlockState(dx,row>>4,row&15),be);
                if(value < -2 || value > plan.limits.length) throw new IllegalArgumentException("Invalid rule contribution");
                if(plan.hasPositions) {
                    short cell=(short)((row<<4)|dx);
                    if(value>0 && plan.limits[value-1].positions()) {
                        if(slice.positions==null) slice.positions=new it.unimi.dsi.fastutil.shorts.Short2IntOpenHashMap(2);
                        slice.positions.put(cell,value);
                    } else if(slice.positions!=null) slice.positions.remove(cell);
                }
                if(value!=0) { scratch[value==-2 ? totals.length-1 : Math.max(0,value)]++; any=true; }
            }
            int[] previous=slice.rows==null ? null : slice.rows.get(row);
            for(int i=0;i<totals.length;i++) totals[i]+=scratch[i]-(previous==null ? 0 : previous[i]);
            if(any) {
                if(slice.rows==null) slice.rows=new Int2ObjectOpenHashMap<>(2);
                if(previous==null) slice.rows.put(row,scratch.clone());
                else System.arraycopy(scratch,0,previous,0,scratch.length);
            } else if(previous!=null) slice.rows.remove(row);
            rowsRead++;
        }

        @Override public void close() {
            if(removed) return;
            removed=true;
            if(DISABLED) return;
            rebuild=null;
            shadowChanged=null;
            arriving.clear();
            regions.clear();
            if(parts!=null) {
                for(var part:parts) part.close();
                parts=null;
            }
            publish();
            observers=null;
            cancel(level.getServer(),this);
            dim.catalog.update(this,false);
            dim.handles.remove(anchor.asLong(),this);
            for(long key:slices.keySet().toLongArray()) detach(key,slices.get(key));
        }
    }
}
