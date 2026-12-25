package dev.oriontech.neoforge.machine;

import dev.kmutliblock.block.entity.EnergyOutputHatchBlockEntity;
import dev.oriontech.neoforge.diode.DiodeBlockEntity;
import dev.oriontech.neoforge.generator.GeneratorBlockEntity;
import dev.oriontech.neoforge.laser.StoredHatchPower;
import dev.oriontech.neoforge.substation.block.entity.SubstationControllerBlockEntity;
import dev.oriontech.neoforge.transformer.TransformerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Debit local storage without drawing from a linked controller or counting the leak as output. */
public final class MachineLeakage {
    private MachineLeakage() {}

    public static long loss(long stored) {
        return Math.ceilDiv(stored, 50L);
    }

    static void apply(BlockEntity be) {
        if (be instanceof StoredHatchPower input) {
            input.consumeEnergy(loss(input.storedEnergy()), false);
            return;
        }
        boolean changed = switch (be) {
            case SingleMachineBlockEntity machine -> machine.leakEnergy();
            case GeneratorBlockEntity generator -> generator.buffer().leakEnergy();
            case TransformerBlockEntity transformer -> transformer.buffer().leakEnergy();
            case DiodeBlockEntity diode -> diode.leakEnergy();
            case dev.oriontech.neoforge.battery.BatteryBufferBlockEntity buffer -> buffer.leakEnergy();
            case SubstationControllerBlockEntity station -> station.leakEnergy();
            case EnergyOutputHatchBlockEntity output -> output.leakEnergy();
            default -> false;
        };
        if (changed) be.setChanged();
    }
}
