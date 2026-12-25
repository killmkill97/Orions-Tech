package dev.oriontech.neoforge.generator;

/** 연료 종류/API와 독립적인 정수 병렬 발전 및 틱당 공유 배출 예산. */
public final class GeneratorBuffer {
    private long energy, outputTick = Long.MIN_VALUE, usedOutput;
    private int parallels;
    private long generated;
    public boolean leakEnergy() {
        if (energy <= 0) return false;
        energy -= dev.oriontech.neoforge.machine.MachineLeakage.loss(energy);
        return true;
    }

    public long energy() { return energy; }
    public int parallels() { return parallels; }
    public long generated() { return generated; }
    public void restore(long stored, long capacity) { energy = Math.clamp(stored, 0, capacity); parallels = 0; generated = 0; }
    public int generate(int fuel, int fuelPerParallel, int energyPerParallel, long maximumOutput, long capacity) {
        parallels = 0; generated = 0;
        if (fuelPerParallel <= 0 || energyPerParallel <= 0 || fuel <= 0 || maximumOutput <= 0) return 0;
        long count = Math.min(maximumOutput / energyPerParallel,
                Math.min(fuel / fuelPerParallel, Math.max(0, capacity - energy) / energyPerParallel));
        parallels = (int) count; generated = count * energyPerParallel; energy += generated;
        return parallels * fuelPerParallel;
    }
    public long acceptGeneration(long amount,long capacity,int count){
        generated=Math.min(Math.max(0,amount),Math.max(0,capacity-energy));energy+=generated;
        parallels=generated>0?count:0;return generated;
    }
    public long available(long tick, long limit) {
        return Math.min(energy, Math.max(0, limit - (outputTick == tick ? usedOutput : 0)));
    }
    public long extract(long tick, long requested, long limit, boolean simulate) {
        long extracted = Math.min(Math.max(0, requested), available(tick, limit));
        if (!simulate && extracted > 0) {
            if (outputTick != tick) { outputTick = tick; usedOutput = 0; }
            usedOutput += extracted; energy -= extracted;
        }
        return extracted;
    }
}

