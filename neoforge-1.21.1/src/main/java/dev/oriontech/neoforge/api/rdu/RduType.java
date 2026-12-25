package dev.oriontech.neoforge.api.rdu;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

/** Stable identity and display unit of a research data type. */
public record RduType(ResourceLocation id, String unit) {
    public RduType {
        Objects.requireNonNull(id);
        if (unit.isBlank()) throw new IllegalArgumentException("Empty RDU unit");
    }
}
