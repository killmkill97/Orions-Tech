package dev.oriontech.neoforge.turbine;

import dev.kmutliblock.block.entity.ApiMachineControllerBlockEntity;
import dev.kmutliblock.block.entity.EnergyOutputHatchBlockEntity;
import dev.kmutliblock.block.entity.FluidHatchBlockEntity;
import dev.oriontech.neoforge.generator.GeneratorRecipe;
import dev.oriontech.neoforge.me.MeDeviceEntity;
import dev.oriontech.neoforge.registry.ModFluids;
import dev.oriontech.neoforge.registry.ModGenerators;
import dev.oriontech.neoforge.registry.ModLargeCombustionTurbine;
import dev.oriontech.neoforge.tool.MachineWorkControl;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** Prepaid fuel batches and oxygen pulses run on independent working-tick clocks. */
public final class LargeCombustionTurbine extends LargeTurbine {
    public static final int BASE_LIMIT = 8192;
    public static final int OXYGEN_PERIOD = 40;
    public static final int FIELDS = 11;
    private static final int MAX_PRESSURE = 4000;
    private static final int SCALE = MAX_PRESSURE * 2;

    private record Input(BlockEntity entity, IFluidHandler handler) {}
    private final List<Input> inputs = new ArrayList<>();
    private boolean blocked;
    private RecipeHolder<GeneratorRecipe> fuel;
    private ResourceLocation cycleId;
    private int elapsed, duration, base, pressure, fuelRate, credit;
    private int oxygenTicks, oxygenUsed, oxygenTarget;

    public LargeCombustionTurbine(ApiMachineControllerBlockEntity owner) {
        super(owner, ModLargeCombustionTurbine.ID, 1, 3, 1);
    }

    // A paused batch retains its base watts, but must not request more oxygen.
    public int baseGeneration() { return generation > 0 ? base : 0; }

    @Override protected boolean missingPart() {
        for (int i = 0; i < inputs.size(); i++) if (inputs.get(i).entity.isRemoved()) return true;
        return false;
    }

    @Override public void close() {
        super.close();
        inputs.clear();
    }

    @Override public void bind(ServerLevel level, List<BlockPos> positions) {
        output = null;
        inputs.clear();
        for (var pos : positions) {
            var be = level.getBlockEntity(pos);
            if (be instanceof EnergyOutputHatchBlockEntity port) output = port;
            if (be instanceof FluidHatchBlockEntity hatch) inputs.add(new Input(hatch, hatch.getFluidHandler()));
            if (be instanceof MeDeviceEntity me) inputs.add(new Input(me, me.fluids()));
        }
        blocked = false;
        if (!positions.isEmpty()) {
            var center = owner.getBlockPos().relative(front);
            for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) {
                if ((x != 0 || y != 0) && !level.isEmptyBlock(center.relative(front.getClockWise(), x).above(y)))
                    blocked = true;
            }
        } else status = Status.IDLE;
        dirty = false;
    }

    private long available(Fluid fluid) {
        long total = 0;
        for (var input : inputs) {
            var handler = input.handler;
            for (int i = 0; i < handler.getTanks(); i++) {
                var stack = handler.getFluidInTank(i);
                if (stack.is(fluid)) total += stack.getAmount();
            }
        }
        return total;
    }

    // Use only the bound hatch inventories, including the local buffer of an ME input.
    private long drain(Fluid fluid, long amount) {
        if (amount == 0) return 0;
        long left = amount;
        for (var input : inputs) {
            var handler = input.handler;
            for (int i = 0; i < handler.getTanks() && left > 0; i++) {
                var stack = handler.getFluidInTank(i);
                if (stack.isEmpty() || !stack.is(fluid)) continue;
                int take = (int) Math.min(left, stack.getAmount());
                left -= handler.drain(stack.copyWithAmount(take), EXECUTE).getAmount();
            }
            if (left == 0) break;
        }
        return amount - left;
    }

    private RecipeHolder<GeneratorRecipe> recipe(ServerLevel level, Fluid fluid) {
        if (fuel != null && fuel.value().fluid() == fluid) return fuel;
        return level.getRecipeManager().getAllRecipesFor(ModGenerators.RECIPE_TYPE.get()).stream()
                .filter(h -> h.value().supportsLargeCombustionTurbine() && h.value().fluid() == fluid)
                .min(Comparator.comparing(RecipeHolder::id)).orElse(null);
    }

    private static int efficiency(int pu) {
        return SCALE + Math.clamp(pu, 0, MAX_PRESSURE);
    }

    public static double fuelEfficiency(int pu) {
        return (double) efficiency(pu) / SCALE;
    }

    public static double oxygenEfficiency(int amount, int target) {
        return target <= 0 ? 1 : 1 + 0.5 * Math.max(0, 1 - Math.abs((double) amount / target - 1));
    }

    private int power(int watts, int limit, long oxygen) {
        double factor = oxygenTicks == 0
                ? oxygenEfficiency((int) Math.min(Integer.MAX_VALUE, oxygen), watts)
                : oxygenEfficiency(oxygenUsed, oxygenTarget);
        return Math.min(limit, (int) Math.round(watts * factor));
    }

    private boolean start(ServerLevel level, int limit, long space, long oxygen) {
        status = Status.NO_FUEL;
        for (var input : inputs) {
            var handler = input.handler;
            for (int slot = 0; slot < handler.getTanks(); slot++) {
                var stack = handler.getFluidInTank(slot);
                if (stack.isEmpty() || stack.is(ModFluids.OXYGEN.get())) continue;
                var next = recipe(level, stack.getFluid());
                if (next == null) continue;
                var r = next.value();
                int sample = owner.recipePressure.displayed(null);
                int rate = efficiency(sample);
                // Carry prepaid fractions of a millibucket, even across a pressure change.
                int prepaid = next.id().equals(cycleId) ? credit * rate / efficiency(pressure) : 0;
                long cost = (long) r.fluidAmount() * SCALE;
                int count = (int) Math.min(Math.min(limit, BASE_LIMIT) / r.energy(),
                        (available(r.fluid()) * rate + prepaid) / cost);
                if (count == 0) continue;
                int watts = count * r.energy();
                if (power(watts, limit, oxygen) > space) {
                    status = Status.FULL;
                    return false;
                }
                long due = count * cost - prepaid;
                long amount = Math.max(0, (due + rate - 1) / rate);
                if (drain(r.fluid(), amount) != amount) return false;
                credit = (int) (amount * rate - due);
                fuelRate = (int) Math.min(Integer.MAX_VALUE, Math.round(2000.0 * cost * count / rate / r.durationTicks()));
                pressure = sample;
                fuel = next;
                cycleId = next.id();
                duration = r.durationTicks();
                base = watts;
                return true;
            }
        }
        return false;
    }

    @Override public boolean run(ServerLevel level) {
        if (output == null || output.isRemoved()) {
            dirty = true;
            return false;
        }
        if (MachineWorkControl.paused(owner)) status = Status.PAUSED;
        else if (blocked) status = Status.BLOCKED;
        else if (output.remainingCapacity() == 0) status = Status.FULL;
        else return generate(level);
        return false;
    }

    private boolean generate(ServerLevel level) {
        var manager = level.getRecipeManager();
        if (cycleId != null && (fuel == null || manager.byKey(cycleId).orElse(null) != fuel)) {
            var saved = manager.byKey(cycleId).orElse(null);
            fuel = null;
            if (saved != null && saved.value() instanceof GeneratorRecipe r && r.supportsLargeCombustionTurbine())
                fuel = recipe(level, r.fluid());
            if (fuel == null || !fuel.id().equals(cycleId) || duration != fuel.value().durationTicks()) {
                cycleId = null;
                elapsed = credit = 0;
                fuel = null;
            }
        }
        int limit = (int) Math.min(BASE_LIMIT * 3 / 2, output.tier().voltage() * output.outputAmps());
        long space = output.remainingCapacity();
        long oxygen = oxygenTicks == 0 ? available(ModFluids.OXYGEN.get()) : 0;
        if (elapsed == 0 && !start(level, limit, space, oxygen)) return false;
        int watts = power(base, limit, oxygen);
        if (watts > space) {
            status = Status.FULL;
            return false;
        }
        if (oxygenTicks == 0) {
            oxygenUsed = (int) Math.min(Integer.MAX_VALUE, drain(ModFluids.OXYGEN.get(), oxygen));
            oxygenTarget = base;
        }
        oxygenTicks = (oxygenTicks + 1) % OXYGEN_PERIOD;
        generation = watts;
        flow = fuelRate;
        output.addGenerated(watts, false);
        status = Status.RUNNING;
        owner.recordControlProgress(++elapsed, duration);
        if (elapsed == duration) elapsed = 0;
        owner.setChanged();
        return true;
    }

    @Override public int reading(int field) {
        return switch (field) {
            case 0 -> status.ordinal();
            case 1 -> elapsed == 0 && generation > 0 ? duration : elapsed;
            case 2 -> duration;
            case 3 -> generation;
            case 4 -> BuiltInRegistries.FLUID.getId(fuel == null ? Fluids.EMPTY : fuel.value().fluid());
            case 5 -> flow;
            case 6 -> elapsed == 0 && generation == 0 ? owner.recipePressure.displayed(null) : pressure;
            case 7 -> oxygenUsed;
            case 8 -> oxygenTarget;
            case 9 -> base;
            case 10 -> oxygenTicks;
            default -> 0;
        };
    }

    @Override public void save(CompoundTag tag) {
        if (cycleId == null) return;
        var data = new CompoundTag();
        data.putString("Fuel", cycleId.toString());
        data.putInt("Elapsed", elapsed);
        data.putInt("Duration", duration);
        data.putInt("Base", base);
        data.putInt("Pressure", pressure);
        data.putInt("Credit", credit);
        data.putInt("Flow", fuelRate);
        data.putInt("OxygenTicks", oxygenTicks);
        data.putInt("OxygenUsed", oxygenUsed);
        data.putInt("OxygenTarget", oxygenTarget);
        tag.put("Combustion", data);
    }

    @Override public void load(CompoundTag tag) {
        var data = tag.getCompound("Combustion");
        fuel = null;
        cycleId = ResourceLocation.tryParse(data.getString("Fuel"));
        duration = Math.max(0, data.getInt("Duration"));
        base = Math.clamp(data.getInt("Base"), 0, BASE_LIMIT);
        elapsed = cycleId == null || base == 0 ? 0 : Math.clamp(data.getInt("Elapsed"), 0, Math.max(0, duration - 1));
        pressure = Math.max(0, data.getInt("Pressure"));
        credit = Math.clamp(data.getInt("Credit"), 0, efficiency(pressure) - 1);
        fuelRate = Math.max(0, data.getInt("Flow"));
        oxygenTicks = Math.clamp(data.getInt("OxygenTicks"), 0, OXYGEN_PERIOD - 1);
        oxygenUsed = Math.max(0, data.getInt("OxygenUsed"));
        oxygenTarget = Math.clamp(data.getInt("OxygenTarget"), 0, BASE_LIMIT);
    }
}
