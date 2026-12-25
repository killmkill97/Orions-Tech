package dev.oriontech.neoforge.heat;

import com.google.gson.*;
import dev.oriontech.neoforge.itempipe.TransferSettings;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

public final class Coolants extends SimpleJsonResourceReloadListener {
    public record Properties(double conductivity, double specificHeat, double minimum, double maximum, double failure) {
        public double capacity(int pipes) { return (double)pipes * HeatNetworks.VOLUME * specificHeat; }
    }

    static Map<Fluid, Properties> entries() { return registry; }
    private static double optional(JsonObject json, String key, double fallback) {
        return json.has(key) ? json.get(key).getAsDouble() : fallback;
    }
    private static Map<Fluid, Properties> registry = Map.of();
    static int version;

    public Coolants() { super(new Gson(), "coolants"); }
    public static Properties get(Fluid fluid) { return registry.get(fluid); }

    // An explicitly registered flowing variant can have its own coolant properties.
    static FluidStack canonical(FluidStack stack) {
        if (stack.isEmpty() || registry.containsKey(stack.getFluid())) return stack;
        var source = TransferSettings.canonical(stack);
        return registry.containsKey(source.getFluid()) ? source : stack;
    }

    @Override protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
        var values = new HashMap<Fluid, Properties>();
        files.forEach((id, entry) -> {
            var json = entry.getAsJsonObject();
            var fluid = BuiltInRegistries.FLUID.getOptional(ResourceLocation.parse(json.get("fluid").getAsString())).orElseThrow();
            double k = json.get("thermal_conductivity").getAsDouble();
            double c = json.get("specific_heat_capacity").getAsDouble();
            double min = optional(json, "minimum_temperature", Double.NEGATIVE_INFINITY);
            double max = optional(json, "maximum_temperature", Double.POSITIVE_INFINITY);
            double failure = optional(json, "pipe_failure_temperature", Double.POSITIVE_INFINITY);
            if (!(k > 0 && c > 0 && min <= max && max <= failure) || !Double.isFinite(k * 100 + c * 100)
                    || values.put(fluid, new Properties(k, c, min, max, failure)) != null)
                throw new IllegalArgumentException("Invalid or duplicate coolant " + id);
        });
        registry = Map.copyOf(values);
        version++;
    }
}
