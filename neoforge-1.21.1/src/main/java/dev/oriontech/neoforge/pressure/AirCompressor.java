package dev.oriontech.neoforge.pressure;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.block.entity.EnergyInputHatchBlockEntity;
import dev.kmutliblock.multiblock.*;
import dev.oriontech.neoforge.registry.ModAirCompressor;
import dev.oriontech.neoforge.tool.MachineWorkControl;
import dev.oriontech.neoforge.validation.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/** Only the loaded structure and its inlet faces are watched. Pressure changes do not rescan the structure. */
public final class AirCompressor implements SectionWatch.Subscriber {
    public static final int POWER=2048, RATE=5;
    public static final int STOPPED=0, RUNNING=1, OBSTRUCTED=2, LOW_POWER=3, PAUSED=4, UNLOADED=5;
    private final ApiMachineControllerBlockEntity owner;
    private final List<WatchedSection> watches=new ArrayList<>();
    private final List<EnergyInputHatchBlockEntity> power=new ArrayList<>();
    private final List<PressureHatch.Entity> outputs=new ArrayList<>();
    private MachineDefinition definition;
    private Direction facing;
    private Bounds bounds;
    private LevelChunk[] columns;
    private boolean dirty=true, blocked;
    private int cursor;
    private int[] shares=new int[0];
    public int status;

    public AirCompressor(ApiMachineControllerBlockEntity owner) { this.owner=owner; }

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
        outputs.clear();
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
            var a=offset(-2,-2,-1);
            var b=offset(2,2,9);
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

    public boolean ready(ServerLevel level) {
        if (!loaded(level)) { status=UNLOADED;return false; }
        var current=MultiblockDefinitions.get(ModAirCompressor.ID).orElse(null);
        if (dirty || definition!=current || ShadowValidation.DISABLED) {
            definition=current;
            owner.refreshStructure(level);
        }
        if (!owner.isFormed()) { status=STOPPED;return false; }
        return true;
    }

    public void bind(ServerLevel level,List<BlockPos> parts) {
        power.clear();
        outputs.clear();
        for (var pos:parts) {
            var be=level.getBlockEntity(pos);
            if (be instanceof EnergyInputHatchBlockEntity hatch) power.add(hatch);
            if (be instanceof PressureHatch.Entity hatch && hatch.role()==PartRole.PRESSURE_OUTPUT) outputs.add(hatch);
        }
        if (parts.isEmpty()) { dirty=false;return; }
        if (shares.length!=outputs.size()) shares=new int[outputs.size()];
        blocked=false;
        for (int y=-1;y<=1;y++) for (int x=-1;x<=1;x++) {
            if (x==0 && y==0) continue;
            if (!level.isEmptyBlock(offset(x,y,-1)) || !level.isEmptyBlock(offset(x,y,9))) blocked=true;
        }
        dirty=false;
    }

    public int highestPressure() {
        int highest=0;
        for (var hatch:outputs) if (!hatch.isRemoved()) highest=Math.max(highest,hatch.stored());
        return highest;
    }

    public boolean run() {
        if (MachineWorkControl.paused(owner)) { status=PAUSED;return false; }
        if (blocked) { status=OBSTRUCTED;return false; }
        if (outputs.isEmpty() || power.isEmpty()) { dirty=true;status=STOPPED;return false; }
        long available=0;
        for (var hatch:power) {
            if (hatch.isRemoved()) { dirty=true;status=STOPPED;return false; }
            available+=hatch.storedEnergy();
        }
        if (available<POWER) { status=LOW_POWER;return false; }
        for (var port:outputs) if (port.isRemoved()) { dirty=true;status=STOPPED;return false; }
        // Allocate the five milli-pu before committing, so ties differ by at most one unit.
        cursor%=outputs.size();
        Arrays.fill(shares,0);
        for (int unit=0;unit<RATE;unit++) {
            int lowest=cursor;
            for (int i=1;i<outputs.size();i++) {
                int candidate=(cursor+i)%outputs.size();
                if (outputs.get(candidate).stored()+shares[candidate]<outputs.get(lowest).stored()+shares[lowest])
                    lowest=candidate;
            }
            shares[lowest]++;
            cursor=(lowest+1)%outputs.size();
        }
        long left=POWER;
        for (var hatch:power) {
            long take=Math.min(left,hatch.storedEnergy());
            hatch.consumeEnergy(take,false);
            left-=take;
            if (left==0) break;
        }
        status=RUNNING;
        owner.recordControlProgress(1,1);
        boolean intact=true;
        for (int i=0;i<shares.length;i++) {
            if (shares[i]==0) continue;
            var port=outputs.get(i);
            port.produce(shares[i]);
            if (owner.isRemoved()) return false;
            if (port.isRemoved()) intact=false;
        }
        return intact;
    }
}
