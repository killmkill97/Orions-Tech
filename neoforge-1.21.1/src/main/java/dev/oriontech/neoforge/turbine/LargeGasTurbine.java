package dev.oriontech.neoforge.turbine;

import dev.kmutliblock.block.entity.*;
import dev.oriontech.neoforge.generator.GeneratorRecipe;
import dev.oriontech.neoforge.me.MeDeviceEntity;
import dev.oriontech.neoforge.registry.ModGenerators;
import dev.oriontech.neoforge.registry.ModLargeGasTurbine;
import dev.oriontech.neoforge.tool.MachineWorkControl;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Mechanical speed changes every working tick. Electrical load is sampled only at cycle boundaries. */
public final class LargeGasTurbine extends LargeTurbine {
    private RotorHolderBlock.Entity holder;
    private FluidHatchBlockEntity tank;
    private IFluidHandler me;
    private RecipeHolder<GeneratorRecipe> fuel;
    private ResourceLocation cycleId;
    private int elapsed, sampledRpm, limit;
    private long credit, unit;

    public LargeGasTurbine(ApiMachineControllerBlockEntity owner) {
        super(owner, ModLargeGasTurbine.ID, 2, 2, 0);
    }

    @Override protected boolean missingPart() {
        return holder != null && holder.isRemoved() || tank != null && tank.isRemoved();
    }

    @Override public void close() {
        super.close();
        if (holder != null && !holder.isRemoved()) holder.release(this);
        holder = null;
        tank = null;
        me = null;
    }

    public void bind(ServerLevel level, List<BlockPos> positions) {
        var previous = holder;
        holder = null;
        output = null;
        tank = null;
        me = null;
        for (var p : positions) {
            var be = level.getBlockEntity(p);
            if (be instanceof RotorHolderBlock.Entity mount) holder = mount;
            if (be instanceof EnergyOutputHatchBlockEntity port) output = port;
            if (be instanceof FluidHatchBlockEntity input) tank = input;
            if (be instanceof MeDeviceEntity device) me = device.fluids();
        }
        if (previous != null && previous != holder) {
            if (!previous.isRemoved()) previous.release(this);
            elapsed = sampledRpm = 0;
        }
        if (holder != null) holder.bind(this);
        if (positions.isEmpty()) {
            elapsed = sampledRpm = limit = 0;
            status = Status.IDLE;
        }
        dirty = false;
    }

    private boolean stop(Status reason) {
        status = reason;
        holder.coast();
        if (holder.rpm() == 0 && elapsed != 0) {
            elapsed = sampledRpm = 0;
            owner.setChanged();
        }
        return false;
    }

    public boolean run(ServerLevel level) {
        if (holder == null || output == null || holder.isRemoved() || output.isRemoved()) {
            dirty = true;
            return false;
        }
        var material = holder.material();
        limit = (int) Math.min(holder.block().maxRpm(material), output.tier().voltage() * output.outputAmps());
        if (material == LargeRotorItem.Material.EMPTY) return stop(Status.NO_ROTOR);
        if (MachineWorkControl.paused(owner)) return stop(Status.PAUSED);
        if (tank == null && me == null) return stop(Status.NO_INPUT);
        if (output.remainingCapacity() == 0) return stop(Status.FULL);

        var manager = level.getRecipeManager();
        if (fuel != null && manager.byKey(fuel.id()).orElse(null) != fuel) fuel = null;
        if (fuel == null && cycleId != null) {
            var saved = manager.byKey(cycleId).orElse(null);
            if (saved != null && saved.value() instanceof GeneratorRecipe r && usable(r)) fuel = find(level, r.fluid());
        }
        if (elapsed == 0 || fuel == null || !usable(fuel.value())) {
            var next = select(level);
            if (next == null) {
                fuel = null;
                return stop(Status.NO_FUEL);
            }
            fuel = next;
        }
        var recipe = fuel.value();
        long price;
        try {
            price = Math.multiplyExact((long) recipe.energy() * recipe.durationTicks(), material.energyPercent);
        } catch (ArithmeticException overflow) {
            return stop(Status.NO_FUEL);
        }
        if (!fuel.id().equals(cycleId) || price != unit || elapsed >= recipe.durationTicks() || sampledRpm > limit) {
            elapsed = 0;
            credit = 0;
            unit = price;
            cycleId = fuel.id();
        }
        if (elapsed == 0) sampledRpm = Math.min(limit, holder.rpm());
        if (output.remainingCapacity() < sampledRpm) return stop(Status.FULL);

        // The prepaid fraction of a millibucket is carried in exact integer units.
        long cost = (long) sampledRpm * 100 * recipe.fluidAmount();
        long due = cost - credit;
        long amount = due <= 0 ? 0 : 1 + (due - 1) / price;
        if (amount > Integer.MAX_VALUE || amount > 0 && !drain(recipe.fluid(), (int) amount)) {
            return stop(Status.NO_FUEL);
        }
        credit = due <= 0 ? -due : (price - due % price) % price;
        generation = sampledRpm;
        flow = (int) Math.min(Integer.MAX_VALUE, Math.round(2000.0 * cost / price));
        output.addGenerated(generation, false);
        status = generation == 0 ? Status.STARTING : Status.RUNNING;
        holder.spin(limit);
        owner.recordControlProgress(++elapsed, recipe.durationTicks());
        if (elapsed == recipe.durationTicks()) elapsed = 0;
        owner.setChanged();
        if (holder.remainingSeconds() == 0) {
            elapsed = sampledRpm = 0;
            status = Status.NO_ROTOR;
            return false;
        }
        return true;
    }

    private boolean usable(GeneratorRecipe r) {
        return r.supportsLargeGasTurbine() && r.minimumVoltage() <= holder.block().tier.voltage();
    }

    private RecipeHolder<GeneratorRecipe> find(ServerLevel level, Fluid fluid) {
        if (fuel != null && fuel.value().fluid() == fluid && usable(fuel.value())) return fuel;
        return level.getRecipeManager().getAllRecipesFor(ModGenerators.RECIPE_TYPE.get()).stream()
                .filter(h -> h.value().fluid() == fluid && usable(h.value()))
                .min(Comparator.comparing(RecipeHolder::id)).orElse(null);
    }

    private RecipeHolder<GeneratorRecipe> select(ServerLevel level) {
        if (tank != null) {
            var stack = tank.storedFluid();
            if (!stack.isEmpty()) return find(level, stack.getFluid());
        } else {
            for (int i = 0; i < me.getTanks(); i++) {
                var stack = me.getFluidInTank(i);
                if (!stack.isEmpty()) {
                    var match = find(level, stack.getFluid());
                    if (match != null) return match;
                }
            }
        }
        return credit > 0 && holder.rpm() > 0 && fuel != null && usable(fuel.value()) ? fuel : null;
    }

    private boolean drain(Fluid fluid, int amount) {
        if (tank != null) return tank.drainFluid(fluid, amount, true);
        var request = new FluidStack(fluid, amount);
        if (me.drain(request, IFluidHandler.FluidAction.SIMULATE).getAmount() != amount) return false;
        return me.drain(request, IFluidHandler.FluidAction.EXECUTE).getAmount() == amount;
    }

    public void save(CompoundTag tag) {
        if (cycleId == null) return;
        tag.putString("TurbineFuel", cycleId.toString());
        tag.putInt("TurbineTicks", elapsed);
        tag.putInt("TurbinePower", sampledRpm);
        tag.putLong("TurbineUnit", unit);
        tag.putLong("TurbineCredit", credit);
    }

    public void load(CompoundTag tag) {
        fuel = null;
        cycleId = ResourceLocation.tryParse(tag.getString("TurbineFuel"));
        elapsed = Math.max(0, tag.getInt("TurbineTicks"));
        sampledRpm = Math.max(0, tag.getInt("TurbinePower"));
        unit = Math.max(0, tag.getLong("TurbineUnit"));
        credit = Math.clamp(tag.getLong("TurbineCredit"), 0L, unit);
    }

    public static final int FIELDS = 8;
    public int reading(int field) {
        return switch (field) {
            case 0 -> status.ordinal();
            case 1 -> holder == null ? 0 : holder.rpm();
            case 2 -> limit;
            case 3 -> generation;
            case 4 -> fuel == null ? 0 : BuiltInRegistries.FLUID.getId(fuel.value().fluid());
            case 5 -> flow;
            case 6 -> holder == null ? 0 : holder.material().ordinal();
            case 7 -> holder == null ? 0 : holder.remainingSeconds();
            default -> 0;
        };
    }
}
