package dev.oriontech.neoforge.menu;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import java.util.function.Supplier;

/** 실제 저장 슬롯만 제공한다. 용기/필터/진행 중 배치는 삭제 대상이 아니다. */
public record FluidClearTarget(Object owner,Supplier<FluidStack> fluid,Runnable clear,IFluidHandler handler) {
    public static FluidClearTarget tank(Object owner,IFluidHandler tank){
        return new FluidClearTarget(owner,()->tank.getFluidInTank(0).copy(),()->tank.drain(Integer.MAX_VALUE,IFluidHandler.FluidAction.EXECUTE),tank);
    }
    public interface Menu {FluidClearTarget fluidClearTarget(int slot);}
}
