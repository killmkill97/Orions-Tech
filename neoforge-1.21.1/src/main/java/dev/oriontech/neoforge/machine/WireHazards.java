package dev.oriontech.neoforge.machine;

import static dev.oriontech.neoforge.machine.MachineHazardConfig.*;

import java.util.List;
import java.util.function.Function;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class WireHazards {
    private WireHazards() {}

    public static long lossCoefficient(long ppm) {
        if (!enabled(QUADRUPLE_LINE_LOSS) || ppm <= 0) return ppm;
        return ppm > Long.MAX_VALUE / 4 ? Long.MAX_VALUE : ppm * 4;
    }

    /** Pick one actual receiver, falling back to the supply if all receivers belong to other mods. */
    public static <T> void shortCircuit(ServerLevel level, BlockEntity source, List<T> sinks, long[] allocations,
                                        Function<T, BlockEntity> lookup) {
        BlockEntity victim = source;
        int candidates = 0;
        for (int i = 0; i < sinks.size(); i++) {
            if (allocations[i] <= 0) continue;
            var be = lookup.apply(sinks.get(i));
            if (MachineHazards.isMachine(be) && !be.isRemoved() && level.random.nextInt(++candidates) == 0) victim = be;
        }
        if (MachineHazards.isMachine(victim)) MachineDestruction.afterShort(victim);
    }
}
