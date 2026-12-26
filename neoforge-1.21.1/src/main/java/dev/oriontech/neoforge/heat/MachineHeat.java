package dev.oriontech.neoforge.heat;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.multiblock.MachineDefinition;
import dev.kmutliblock.recipe.MultiblockRecipe;
import dev.oriontech.neoforge.machine.MachineDestruction;
import dev.oriontech.neoforge.machine.MachineHazardConfig;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

public final class MachineHeat {
    public static final int NORMAL = 180, TRIP = 360;
    private final ApiMachineControllerBlockEntity owner;
    private final List<HeatHatch.Entity> ports = new ArrayList<>();
    public ThermalBody body = new ThermalBody(1);
    private long defaultRate;
    private double credit;
    public long generated;
    public boolean tripped;
    public boolean working;
    public int workingLanes;

    private final int normal, tripTemperature;

    public MachineHeat(ApiMachineControllerBlockEntity owner) { this(owner, NORMAL); }
    public MachineHeat(ApiMachineControllerBlockEntity owner, int normal) {
        this(owner, normal, TRIP);
    }
    public MachineHeat(ApiMachineControllerBlockEntity owner, int normal, int tripTemperature) {
        this.tripTemperature = tripTemperature;
        this.owner = owner;
        this.normal = normal;
    }
    public boolean available() {
        return owner.isFormed() && !owner.isRemoved() && owner.getLevel() instanceof ServerLevel level
                && level.hasChunkAt(owner.getBlockPos());
    }
    public void detach() {
        for (var hatch : ports) if (hatch.owner == this) hatch.owner = null;
        ports.clear();
    }
    public void bind(ServerLevel level, MachineDefinition definition, List<BlockPos> parts) {
        detach();
        int capacity = Math.max(1,definition.heatCapacity());
        if (body.capacity != capacity) {
            long stored = body.heat();
            body = new ThermalBody(capacity);
            body.setHeat(stored);
        }
        defaultRate = definition.microHuPerFe();
        for (var pos : parts) {
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof HeatHatch.Entity hatch
                    && (hatch.owner == null || !hatch.owner.available())) {
                ports.add(hatch);
                hatch.owner = this;
            }
        }
    }
    public long flow() {
        long sum=0;
        for (var hatch : ports) sum += hatch.flow;
        return sum;
    }
    public void changed() { owner.setChanged(); }
    public double speed() {
        return tripped ? 0 : ThermalBody.speedAt(body.temperature(), normal);
    }
    public void begin() {
        generated = 0;
        workingLanes = 0;
        working = false;
        if (tripped && body.temperature() <= normal) {
            tripped = false;
            changed();
        }
    }
    public boolean work(MultiblockRecipe recipe, long power) {
        if (recipe.microHuPerTick() >= 0) {
            int lanes = recipe.parallelCosts().heatMultiplier(Math.max(1, owner.batchParallel()));
            return workFixed(Math.min(recipe.microHuPerTick(), Long.MAX_VALUE / lanes) * lanes);
        }
        // The electrical draw already includes every lane.
        if (!recipe.parallelCosts().heat()) power /= Math.max(1, owner.batchParallel());
        long rate = recipe.microHuPerFe() < 0 ? defaultRate : recipe.microHuPerFe();
        return workFixed(power * Math.min(rate,(Long.MAX_VALUE-body.heat())/Math.max(1,power)));
    }
    public void generate(long microHu) {
        generated = Math.min(microHu, Long.MAX_VALUE - body.heat());
        body.add(generated);
    }
    public boolean workFixed(long microHu) {
        credit += speed();
        working = true;
        workingLanes = owner.batchParallel();
        generate(microHu);
        if (credit < 1) return false;
        credit -= 1;
        return true;
    }
    public boolean trip(ServerLevel level) {
        if (tripped || body.temperature() < tripTemperature) return tripped;
        tripped = true;
        working = false;
        changed();
        boolean violent = MachineHazardConfig.enabled(MachineHazardConfig.VIOLENT_EXPLOSIONS);
        for (var hatch : List.copyOf(ports)) {
            if (hatch.isRemoved() || !level.hasChunkAt(hatch.getBlockPos())) continue;
            if (violent) MachineDestruction.destroy(hatch);
            else level.removeBlock(hatch.getBlockPos(),false);
        }
        return true;
    }
    public void load(CompoundTag tag) {
        body.setHeat(tag.getLong("HeatMicroHU"));
        credit = Math.clamp(tag.getDouble("ThermalWork"),0,1);
        tripped = tag.getBoolean("Overheated");
    }
    public void save(CompoundTag tag) {
        tag.putLong("HeatMicroHU",body.heat());
        tag.putDouble("ThermalWork",credit);
        tag.putBoolean("Overheated",tripped);
    }
}
