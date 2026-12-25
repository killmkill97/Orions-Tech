package dev.oriontech.neoforge.heat;

import com.google.gson.Gson;
import dev.oriontech.neoforge.machine.PowerTier;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/** Only the inputs travel to the server. No simulation state belongs to the world. */
record HeatPlan(String fluid, int pipes, List<Source> sources, List<Sink> sinks) {
    static final int MAX_GROUPS = 48;
    static final int MAX_LENGTH = 24000;
    private static final Gson JSON = new Gson();

    record Source(double generation, int count, double normal, double capacity, int hatches, double failure) {
        static Source tmc() {
            return new Source(8192, 1, MachineHeat.NORMAL, 10000, 2, MachineHeat.TRIP);
        }
        boolean valid() {
            return generation >= 0 && generation <= 1e8 && count > 0 && count <= 1000000
                    && normal >= ThermalBody.AMBIENT && normal < failure && failure <= 1000000
                    && capacity >= 0.001 && capacity <= 1e10 && hatches > 0 && hatches <= 10000;
        }
    }
    record Sink(double maximum, int count, double coefficient, double minimum) {
        static Sink fan(PowerTier tier, int count) {
            int lanes = CoolingFan.lanes(tier);
            return new Sink(CoolingFan.BASE_REMOVAL * lanes, count,
                    CoolingFan.BASE_COEFFICIENT * lanes, ThermalBody.AMBIENT);
        }
        boolean valid() {
            return maximum >= 0 && maximum <= 1e8 && count > 0 && count <= 1000000
                    && coefficient >= 0 && coefficient <= 1e8
                    && minimum >= ThermalBody.AMBIENT && minimum <= 1000000;
        }
    }

    HeatPlan {
        sources = List.copyOf(sources);
        sinks = List.copyOf(sinks);
    }

    boolean valid() {
        return fluid != null && fluid.length() <= 256 && ResourceLocation.tryParse(fluid) != null
                && pipes > 0 && pipes <= 1000000 && sources.size() <= MAX_GROUPS && sinks.size() <= MAX_GROUPS
                && sources.stream().allMatch(Source::valid) && sinks.stream().allMatch(Sink::valid);
    }

    static HeatPlan initial(String fluid) {
        return new HeatPlan(fluid, 10, List.of(Source.tmc()), List.of(Sink.fan(PowerTier.EV, 2)));
    }

    String encode() { return JSON.toJson(this); }

    static HeatPlan decode(String text) {
        if (text.isEmpty() || text.length() > MAX_LENGTH) return null;
        try {
            HeatPlan plan = JSON.fromJson(text, HeatPlan.class);
            return plan != null && plan.valid() ? plan : null;
        } catch (RuntimeException invalid) {
            return null;
        }
    }
}
