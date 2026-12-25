package dev.oriontech.neoforge.turbine;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.block.entity.EnergyOutputHatchBlockEntity;
import dev.kmutliblock.multiblock.MachineDefinition;
import dev.kmutliblock.multiblock.MultiblockDefinitions;
import dev.oriontech.neoforge.validation.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/** Shared section subscriptions for horizontal turbines, including any intake clearance. */
public abstract class LargeTurbine implements SectionWatch.Subscriber {
    public enum Status { IDLE, STARTING, RUNNING, NO_ROTOR, NO_INPUT, NO_FUEL, FULL, PAUSED, UNLOADED, BLOCKED }
    protected final ApiMachineControllerBlockEntity owner;
    protected EnergyOutputHatchBlockEntity output;
    protected Status status = Status.IDLE;
    protected int generation, flow;
    private final ResourceLocation id;
    private final int left, back, clearance;
    private final List<WatchedSection> watches = new ArrayList<>();
    private final LevelChunk[] columns = new LevelChunk[4];
    protected Direction front;
    private BlockPos low, high;
    private MachineDefinition definition;
    protected boolean dirty = true;

    protected LargeTurbine(ApiMachineControllerBlockEntity owner, ResourceLocation id, int left, int back, int clearance) {
        this.owner = owner;
        this.id = id;
        this.left = left;
        this.back = back;
        this.clearance = clearance;
    }

    public Status status() { return status; }
    public int generation() { return generation; }
    public abstract boolean run(ServerLevel level);
    public abstract void bind(ServerLevel level, List<BlockPos> positions);
    public abstract int reading(int field);
    public abstract void save(CompoundTag tag);
    public abstract void load(CompoundTag tag);
    protected abstract boolean missingPart();

    @Override public void changed(long section, int local, boolean entityOnly) {
        if (dirty) return;
        int x = (SectionPos.x(section) << 4) + (local & 15);
        int y = (SectionPos.y(section) << 4) + (local >> 8);
        int z = (SectionPos.z(section) << 4) + ((local >> 4) & 15);
        if (x >= low.getX() && x <= high.getX() && y >= low.getY() && y <= high.getY()
                && z >= low.getZ() && z <= high.getZ()) dirty = true;
    }

    @Override public void invalidateSection(long key) { dirty = true; }

    private void unsubscribe() {
        for (var section : watches) section.unsubscribe(this);
        watches.clear();
        Arrays.fill(columns, null);
        dirty = true;
    }

    public void close() {
        unsubscribe();
        output = null;
    }

    public boolean loaded(ServerLevel level) {
        var facing = owner.getBlockState().getValue(MachineControllerBlock.FACING);
        if (front != facing) {
            unsubscribe();
            front = facing;
            var p = owner.getBlockPos();
            var a = p.relative(front.getCounterClockWise(), left).relative(front, clearance).below();
            var b = p.relative(front.getClockWise()).relative(front.getOpposite(), back).above();
            low = new BlockPos(Math.min(a.getX(), b.getX()), a.getY(), Math.min(a.getZ(), b.getZ()));
            high = new BlockPos(Math.max(a.getX(), b.getX()), b.getY(), Math.max(a.getZ(), b.getZ()));
        }
        int i = 0;
        for (int x = low.getX() >> 4; x <= high.getX() >> 4; x++) {
            for (int z = low.getZ() >> 4; z <= high.getZ() >> 4; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    unsubscribe();
                    return false;
                }
                if (columns[i] != chunk) {
                    if (columns[i] != null) unsubscribe();
                    columns[i] = chunk;
                    for (int y = Math.max(level.getMinSection(), low.getY() >> 4);
                            y <= Math.min(level.getMaxSection() - 1, high.getY() >> 4); y++) {
                        if (chunk.getSection(chunk.getSectionIndexFromSectionY(y)) instanceof WatchedSection watched) {
                            watched.subscribe(SectionPos.asLong(x, y, z), this);
                            watches.add(watched);
                        }
                    }
                }
                i++;
            }
        }
        return true;
    }

    public boolean ready(ServerLevel level) {
        generation = flow = 0;
        if (!loaded(level)) {
            status = Status.UNLOADED;
            return false;
        }
        var current = MultiblockDefinitions.get(id).orElse(null);
        if (dirty || current != definition || ShadowValidation.DISABLED || missingPart()
                || output != null && output.isRemoved()) {
            definition = current;
            owner.refreshStructure(level);
        }
        return owner.isFormed();
    }

}
