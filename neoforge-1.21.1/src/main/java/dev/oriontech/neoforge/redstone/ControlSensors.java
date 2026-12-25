package dev.oriontech.neoforge.redstone;

import java.util.Objects;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/** Server-side readings. Bind suppliers once, then sample only the selected output condition. */
public record ControlSensors(@Nullable LongSupplier microHu, Pressure pressure, @Nullable IntSupplier pu) {
    public static final ControlSensors NONE = new ControlSensors(null, Pressure.NONE, null);

    public enum Pressure { NONE, GENERIC, INPUT, PEAK_OUTPUT }

    public interface Source {
        ControlSensors controlSensors();
    }

    public ControlSensors {
        Objects.requireNonNull(pressure);
        if ((pressure == Pressure.NONE) != (pu == null)) throw new IllegalArgumentException("Missing or unexpected pressure source");
    }

    public ControlSensors withHeat(LongSupplier storedMicroHu) {
        return new ControlSensors(Objects.requireNonNull(storedMicroHu), pressure, pu);
    }

    public ControlSensors withPressure(Pressure kind, IntSupplier storedPu) {
        return new ControlSensors(microHu, kind, Objects.requireNonNull(storedPu));
    }

    static ControlSensors of(BlockEntity host) {
        if (host instanceof ControlHatch.Entity hatch) host = hatch.controller();
        return host instanceof Source source ? source.controlSensors() : NONE;
    }
}
