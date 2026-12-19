package dev.oriontech.neoforge.compat;

import dev.kmutliblock.block.entity.EnergyInputHatchBlockEntity;

/** A capacity probe may offer more than a hatch accepts; execution still enforces the original overload rules. */
public final class HatchPowerSimulation {
    private HatchPowerSimulation() {}
    public static long offer(EnergyInputHatchBlockEntity hatch,long amount,boolean simulate) {
        return simulate&&amount>0?Math.min(amount,hatch.maximumInputPower()):amount;
    }
}
