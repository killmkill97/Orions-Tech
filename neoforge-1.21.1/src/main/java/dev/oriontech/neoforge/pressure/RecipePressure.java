package dev.oriontech.neoforge.pressure;

import dev.kmutliblock.multiblock.PartRole;
import dev.kmutliblock.recipe.MultiblockRecipe;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

/** A controller's pressure budget survives short batches, pauses and chunk reloads. */
public final class RecipePressure {
    private static final int SECOND = 20;
    private List<PressureHatch.Entity> inputs = List.of();
    private PressureRequirement defaults;
    private int workingTicks;
    private long accrued;

    public void bind(ServerLevel level, List<BlockPos> parts, PressureRequirement defaults) {
        this.defaults = defaults;
        inputs = List.of();
        for (var pos : parts) {
            if (level.hasChunkAt(pos) && level.getBlockState(pos).getBlock() instanceof PressureHatch block
                    && block.role == PartRole.PRESSURE_INPUT && level.getBlockEntity(pos) instanceof PressureHatch.Entity hatch) {
                if (inputs.isEmpty()) inputs = new ArrayList<>();
                inputs.add(hatch);
            }
        }
    }

    public PressureRequirement requirement(MultiblockRecipe recipe) {
        return recipe != null && recipe.pressure() != null ? recipe.pressure() : defaults;
    }

    private PressureHatch.Entity select(PressureRequirement rule, long amount) {
        PressureHatch.Entity best = null;
        for (int i = 0; i < inputs.size(); i++) {
            var hatch = inputs.get(i);
            if (hatch.isRemoved() || hatch.getLevel() == null || !hatch.getLevel().hasChunkAt(hatch.getBlockPos())) continue;
            int stored = hatch.stored();
            if (stored >= amount && (rule == null || rule.matches(stored))
                    && (best == null || stored > best.stored())) best = hatch;
        }
        return best;
    }

    public boolean hasInputs() { return !inputs.isEmpty(); }

    public int displayed(MultiblockRecipe recipe) {
        var hatch = select(requirement(recipe), 0);
        if (hatch == null) hatch = select(null, 0);
        return hatch == null ? 0 : hatch.stored();
    }

    public long rate(MultiblockRecipe recipe, int lanes) {
        var rule = requirement(recipe);
        if (rule == null) return 0;
        return (long) rule.perSecond() * (recipe == null ? 1 : recipe.parallelCosts().pressureMultiplier(lanes));
    }

    public boolean available(MultiblockRecipe recipe, int lanes) {
        var rule = requirement(recipe);
        if (rule == null) return true;
        long rate = rate(recipe, lanes);
        return select(rule, rate == 0 ? 0 : Math.max(rate, (accrued + rate) / SECOND)) != null;
    }

    /** Charge at most one hatch per working second, using the effective rate of each tick. */
    public boolean progress(MultiblockRecipe recipe, int lanes) {
        var rule = requirement(recipe);
        if (rule == null || rule.perSecond() == 0) return true;
        long next = accrued + rate(recipe, lanes);
        if (workingTicks + 1 == SECOND) {
            long amount = next / SECOND;
            var hatch = select(rule, amount);
            if (hatch == null || !hatch.consume((int) amount, false)) return false;
            accrued = next % SECOND;
            workingTicks = 0;
        } else {
            accrued = next;
            workingTicks++;
        }
        return true;
    }

    public void load(CompoundTag tag) {
        workingTicks = Math.clamp(tag.getInt("PressureTicks"), 0, SECOND - 1);
        accrued = Math.clamp(tag.getLong("PressureAccrued"), workingTicks, (long) workingTicks * Integer.MAX_VALUE + SECOND - 1);
    }

    public void save(CompoundTag tag) {
        if (workingTicks != 0) tag.putInt("PressureTicks", workingTicks);
        if (accrued != 0) tag.putLong("PressureAccrued", accrued);
    }
}
