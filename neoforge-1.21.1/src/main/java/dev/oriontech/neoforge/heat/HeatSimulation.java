package dev.oriontech.neoforge.heat;

import java.util.ArrayList;
import java.util.List;
import static dev.oriontech.neoforge.heat.ThermalBody.UNIT;

/** Local, fixed-step simulation. Each source body holds the heat of one representative machine. */
final class HeatSimulation {
    enum Stop { NONE, MACHINE, PIPE, OVERFLOW }

    final HeatPlan plan;
    final Coolants.Properties fluid;
    final ThermalBody network;
    final List<ThermalBody.Link> sources;
    final long[] cooling;
    private final long[] emission;
    long ticks;
    long generated, transferred, removed;
    double totalGenerated, totalTransferred, totalRemoved;
    Stop stop = Stop.NONE;
    int failedGroup = -1;

    HeatSimulation(HeatPlan plan, Coolants.Properties fluid) {
        this.plan = plan;
        this.fluid = fluid;
        network = new ThermalBody(fluid.capacity(plan.pipes()));
        sources = new ArrayList<>(plan.sources().size());
        emission = new long[plan.sources().size()];
        cooling = new long[plan.sinks().size()];
        for (var source : plan.sources()) {
            var link = new ThermalBody.Link(network, fluid.conductivity(), source.count(), source.hatches());
            link.machine = new ThermalBody(source.capacity());
            emission[sources.size()] = Math.round(source.generation() * UNIT);
            sources.add(link);
        }
        if (network.temperature() >= fluid.failure()) stop = Stop.PIPE;
    }

    double temperature(int group) { return sources.get(group).machine.temperature(); }
    double speed(int group) { return ThermalBody.speedAt(temperature(group), plan.sources().get(group).normal()); }
    boolean outside() {
        return network.temperature() < fluid.minimum() || network.temperature() > fluid.maximum();
    }

    private boolean failed() {
        for (int i = 0; i < sources.size(); i++) {
            if (temperature(i) >= plan.sources().get(i).failure()) {
                failedGroup = i;
                stop = Stop.MACHINE;
                return true;
            }
        }
        if (network.temperature() >= fluid.failure()) stop = Stop.PIPE;
        return stop != Stop.NONE;
    }

    void step() {
        if (stop != Stop.NONE) return;
        ticks++;
        generated = transferred = removed = 0;
        java.util.Arrays.fill(cooling, 0);
        try {
            for (int i = 0; i < sources.size(); i++) {
                var link = sources.get(i);
                link.machine.add(emission[i]);
                generated = Math.addExact(generated, Math.multiplyExact(emission[i], link.machines));
            }
            totalGenerated += generated / (double)UNIT;
            if (failed()) return;

            ThermalBody.exchange(sources);
            for (int i = 0; i < sources.size(); i++) transferred = Math.addExact(transferred, sources.get(i).transfer);
            totalTransferred += transferred / (double)UNIT;
            if (failed()) return;

            network.beginCooling();
            for (int i = 0; i < cooling.length; i++) {
                var sink = plan.sinks().get(i);
                cooling[i] = network.cool(sink.maximum(), sink.coefficient(), sink.minimum(), sink.count());
                removed += cooling[i];
            }
            totalRemoved += removed / (double)UNIT;
        } catch (ArithmeticException overflow) {
            stop = Stop.OVERFLOW;
        }
    }
}
