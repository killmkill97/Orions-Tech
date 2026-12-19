package dev.oriontech.neoforge.client;

import dev.oriontech.neoforge.pipe.PipeThermal;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.fluids.FluidStack;

/** 공용 유체 툴팁 표기. NeoForge 온도(K)를 OT 표시 기준인 섭씨로 바꾼다. */
public final class FluidTooltip {
    private FluidTooltip() {}

    public static Component temperature(FluidStack fluid) {
        int celsius=PipeThermal.celsius(fluid.getFluidType().getTemperature(fluid));
        return Component.translatable("tooltip.orionstech.fluid.temperature",celsius);
    }

    public static void append(java.util.List<Component> lines,FluidStack fluid) {
        if(!fluid.isEmpty())lines.add(temperature(fluid));
    }
}
