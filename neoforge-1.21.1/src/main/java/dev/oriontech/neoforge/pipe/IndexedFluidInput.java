package dev.oriontech.neoforge.pipe;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** 다중 탱크의 지정 칸만 채우는 OT 핸들러. 기본 fill은 특정 칸을 보장하지 않는다. */
public interface IndexedFluidInput extends IFluidHandler {
    int fillTank(int slot, FluidStack fluid, FluidAction action);
}
