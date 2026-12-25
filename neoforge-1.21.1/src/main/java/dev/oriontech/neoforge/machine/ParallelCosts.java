package dev.oriontech.neoforge.machine;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.GsonHelper;

/** Only the amounts spent or generated scale. Thresholds and electrical power are separate. */
public record ParallelCosts(boolean heat, boolean pressure) {
    public static final ParallelCosts FIXED = new ParallelCosts(false, false);
    public static final ParallelCosts TMC = new ParallelCosts(false, true);
    public static final Codec<ParallelCosts> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("heat", false).forGetter(ParallelCosts::heat),
            Codec.BOOL.optionalFieldOf("pressure", false).forGetter(ParallelCosts::pressure)
    ).apply(i, ParallelCosts::new));

    public static ParallelCosts read(JsonObject recipe, ParallelCosts defaults) {
        if (!recipe.has("parallel_costs")) return defaults;
        var costs = GsonHelper.getAsJsonObject(recipe, "parallel_costs");
        return new ParallelCosts(GsonHelper.getAsBoolean(costs, "heat", defaults.heat),
                GsonHelper.getAsBoolean(costs, "pressure", defaults.pressure));
    }

    public void write(JsonObject recipe) {
        var costs = new JsonObject();
        costs.addProperty("heat", heat);
        costs.addProperty("pressure", pressure);
        recipe.add("parallel_costs", costs);
    }

    public int heatMultiplier(int lanes) { return heat ? lanes : Math.min(1, lanes); }
    public int pressureMultiplier(int lanes) { return pressure ? lanes : Math.min(1, lanes); }
    public int flags() { return (heat ? 1 : 0) | (pressure ? 2 : 0); }
    public static ParallelCosts fromFlags(int flags) {
        return new ParallelCosts((flags & 1) != 0, (flags & 2) != 0);
    }
    public String heatMark() { return heat ? "*" : ""; }
    public String pressureMark() { return pressure ? "*" : ""; }
}
