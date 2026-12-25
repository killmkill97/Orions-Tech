package dev.oriontech.neoforge.databank;

import dev.oriontech.neoforge.api.rdu.*;
import dev.oriontech.neoforge.heat.ThermalBody;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.block.entity.EnergyInputHatchBlockEntity;
import dev.kmutliblock.multiblock.*;
import dev.oriontech.neoforge.registry.ModDataBank;
import dev.oriontech.neoforge.tool.MachineWorkControl;
import dev.oriontech.neoforge.validation.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/** A single persistent ledger shared by every access port of a formed bank. */
public final class DataBank implements SectionWatch.Subscriber {
    public static final int LIMIT = 32768;
    private final Map<RduStack, Integer> amounts = new LinkedHashMap<>();
    private final Map<RduType, Integer> totals = new HashMap<>();
    private final List<DataAccessHatch.Entity> ports = new ArrayList<>();
    private final ApiMachineControllerBlockEntity owner;
    private final List<WatchedSection> watches = new ArrayList<>();
    private final List<EnergyInputHatchBlockEntity> power = new ArrayList<>();
    private MachineDefinition definition;
    private Direction facing;
    private Bounds bounds;
    private LevelChunk[] columns;
    private boolean dirty = true;
    private long poweredAt = Long.MIN_VALUE;
    private long total;
    private int demand;
    private int remainder;
    String status = "offline";
    int version;

    public DataBank(ApiMachineControllerBlockEntity owner) { this.owner = owner; }

    @Override public void changed(long key,int local,boolean entityOnly) {
        int x=(SectionPos.x(key)<<4)+(local&15), y=(SectionPos.y(key)<<4)+(local>>8), z=(SectionPos.z(key)<<4)+((local>>4)&15);
        if (bounds.contains(x,y,z)) dirty=true;
    }
    @Override public void invalidateSection(long key) { dirty=true; }

    public void close() {
        for (var section:watches) section.unsubscribe(this);
        watches.clear();
        columns=null;
        power.clear();
        detach();
        dirty=true;
    }

    private BlockPos offset(int x,int y,int z) {
        return owner.getBlockPos().relative(facing.getClockWise(),x).above(y).relative(facing.getOpposite(),z);
    }

    public boolean loaded(ServerLevel level) {
        var front=owner.getBlockState().getValue(MachineControllerBlock.FACING);
        if (front!=facing) {
            close();
            facing=front;
            var a=offset(-2,-1,0);
            var b=offset(2,1,2);
            bounds=new Bounds(Math.min(a.getX(),b.getX()),a.getY(),Math.min(a.getZ(),b.getZ()),
                    Math.max(a.getX(),b.getX()),b.getY(),Math.max(a.getZ(),b.getZ()));
        }
        int x0=bounds.x0()>>4,x1=bounds.x1()>>4,z0=bounds.z0()>>4,z1=bounds.z1()>>4;
        int i=0;
        for (int x=x0;x<=x1;x++) for (int z=z0;z<=z1;z++) {
            var chunk=level.getChunkSource().getChunkNow(x,z);
            if (chunk==null) { close();return false; }
            if (columns!=null && columns[i]!=chunk) close();
            i++;
        }
        if (columns==null) {
            columns=new LevelChunk[i];
            i=0;
            for (int x=x0;x<=x1;x++) for (int z=z0;z<=z1;z++) {
                var chunk=level.getChunkSource().getChunkNow(x,z);
                columns[i++]=chunk;
                for (int y=Math.max(level.getMinSection(),bounds.y0()>>4);y<=Math.min(level.getMaxSection()-1,bounds.y1()>>4);y++) {
                    if (chunk.getSection(chunk.getSectionIndexFromSectionY(y)) instanceof WatchedSection section) {
                        section.subscribe(SectionPos.asLong(x,y,z),this);
                        watches.add(section);
                    }
                }
            }
        }
        return true;
    }

    private void detach() {
        for (var port : ports) if (port.bank == this) port.bank = null;
        ports.clear();
        poweredAt = Long.MIN_VALUE;
    }

    public void bind(ServerLevel level, List<BlockPos> parts) {
        detach();
        power.clear();
        dirty = false;
        for (var pos : parts) {
            if (!level.hasChunkAt(pos)) { dirty = true; continue; }
            var part = level.getBlockEntity(pos);
            if (part instanceof EnergyInputHatchBlockEntity hatch) power.add(hatch);
            if (part instanceof DataAccessHatch.Entity port && (port.bank == null || port.bank.owner.isRemoved())) {
                ports.add(port);
                port.bank = this;
            }
        }
    }

    BlockPos position() { return owner.getBlockPos(); }
    boolean formed() { return columns != null && owner.isFormed(); }
    boolean online() {
        return !dirty && !owner.isRemoved() && owner.isFormed() && owner.getLevel() instanceof ServerLevel world
                && poweredAt == world.getGameTime() && owner.thermal.body.temperature() < 200;
    }

    public boolean ready(ServerLevel level) {
        owner.thermal.begin();
        status = "offline";
        if (!loaded(level)) {
            owner.thermal.detach();
            return false;
        }
        var current = MultiblockDefinitions.get(ModDataBank.ID).orElse(null);
        if (dirty || current != definition || ShadowValidation.DISABLED) {
            definition = current;
            owner.refreshStructure(level);
        }
        return owner.isFormed() && !dirty;
    }

    public boolean run(ServerLevel level) {
        var heat = owner.thermal;
        if (heat.trip(level) || MachineWorkControl.paused(owner)) return false;
        long stored = 0;
        for (var hatch : power) {
            if (hatch.isRemoved()) { dirty = true; return false; }
            stored += hatch.storedEnergy();
        }
        // An empty bank needs a live supply to accept its first transfer, but draws zero.
        if (stored < Math.max(1, demand)) { status = "unpowered"; return false; }
        long remaining = demand;
        for (var hatch : power) {
            if (remaining <= 0) break;
            long take = Math.min(remaining, hatch.storedEnergy());
            if (take > 0) hatch.consumeEnergy(take, false);
            remaining -= take;
        }
        // Carry fractional micro-HU so even one RDU generates exactly one HU in 128 ticks.
        long numerator = total * ThermalBody.UNIT + remainder;
        remainder = (int)(numerator % 128);
        heat.generate(numerator / 128);
        if (heat.generated > 0) owner.setChanged();
        if (heat.trip(level) || heat.body.temperature() >= 200) {
            status = "overheated";
            return false;
        }
        status = "online";
        long now = level.getGameTime();
        if (poweredAt != now - 1) wake();
        poweredAt = now;
        return true;
    }

    private void wake() { for (var port : ports) port.wake(); }
    private void record(RduStack key, int delta) {
        int before = amounts.size();
        if (amounts.merge(key, delta, Integer::sum) == 0) amounts.remove(key);
        if (before != amounts.size()) version++;
        if (totals.merge(key.type(), delta, Integer::sum) == 0) totals.remove(key.type());
        total += delta;
        int maximum = 0;
        for (int amount : totals.values()) maximum = Math.max(maximum, amount);
        demand = (maximum + 7) / 8;
    }

    int demand() { return demand; }
    int count(RduStack key) { return amounts.getOrDefault(key, 0); }
    int used(RduType type) { return totals.getOrDefault(type, 0); }
    Set<RduStack> sources() { return Collections.unmodifiableSet(amounts.keySet()); }

    long insert(RduStack offered, boolean simulate) {
        int moved = (int)Math.min(offered.amount(), LIMIT - used(offered.type()));
        if (moved > 0 && !simulate) {
            record(offered.withAmount(0), moved);
            owner.setChanged();
            wake();
        }
        return moved;
    }
    long extract(RduStack requested, boolean simulate) {
        var key = requested.withAmount(0);
        int moved = (int)Math.min(requested.amount(), count(key));
        if (moved > 0 && !simulate) {
            record(key, -moved);
            owner.setChanged();
            wake();
        }
        return moved;
    }

    static CompoundTag write(RduStack data) {
        var tag = new CompoundTag();
        tag.putString("Type", data.type().id().toString());
        var source = new CompoundTag();
        data.source().forEach(source::putString);
        tag.put("Source", source);
        tag.putLong("Amount", data.amount());
        return tag;
    }
    static RduStack read(CompoundTag tag) {
        var id = ResourceLocation.tryParse(tag.getString("Type"));
        var type = id == null ? null : RduTypes.find(id).orElse(null);
        if (type == null) return null;
        var source = tag.getCompound("Source");
        var map = new TreeMap<String, String>();
        for (String key : source.getAllKeys()) map.put(key, source.getString(key));
        return new RduStack(type, Math.max(0, tag.getLong("Amount")), map);
    }
    public void save(CompoundTag tag) {
        var list = new ListTag();
        amounts.forEach((key, amount) -> list.add(write(key.withAmount(amount))));
        tag.put("ResearchData", list);
        tag.putInt("HeatRemainder", remainder);
    }
    public void load(CompoundTag tag) {
        version++;
        amounts.clear();
        totals.clear();
        total = demand = 0;
        remainder = tag.getInt("HeatRemainder") & 127;
        for (Tag element : tag.getList("ResearchData", Tag.TAG_COMPOUND)) {
            var entry = read((CompoundTag)element);
            if (entry == null) continue;
            int amount = (int)Math.min(entry.amount(), LIMIT - used(entry.type()));
            if (amount > 0) record(entry.withAmount(0), amount);
        }
    }
}
