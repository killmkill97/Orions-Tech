package dev.oriontech.neoforge.compat;

import dev.kmutliblock.block.entity.EnergyInputHatchBlockEntity;
import dev.kmutliblock.block.entity.EnergyOutputHatchBlockEntity;
import dev.oriontech.neoforge.machine.SingleMachineBlockEntity;
import dev.oriontech.neoforge.transformer.TransformerBlockEntity;
import net.minecraft.core.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.entity.BlockEntity;

/** 접속 가능한 면과 현재 전력을 받을 여유를 분리한다. 실제 전력 전송 조건은 변경하지 않는다. */
public final class MachineWireConnections {
    private MachineWireConnections(){}
    public static boolean supportsInput(BlockGetter getter,BlockPos pos,Direction side){
        if(getter instanceof Level level&&!level.hasChunkAt(pos))return false;
        return supportsInput(getter.getBlockEntity(pos),side);
    }
    public static boolean supportsInput(BlockEntity machine,Direction side){
        if(machine==null||machine.isRemoved()||side==null)return false;
        if(machine instanceof dev.spacedcore.rocket.RocketEnergyLoader)return true;
        if(machine instanceof dev.oriontech.neoforge.grid.GridController.Node)return true;
        if(machine instanceof dev.oriontech.neoforge.grid.OvercurrentFuse.Box)return true;
        if(machine instanceof dev.oriontech.neoforge.battery.BatteryBufferBlockEntity buffer)return buffer.connects(side);
        if(machine.getBlockState().getBlock() instanceof dev.oriontech.neoforge.laser.LaserPorts.Optical)return false;
        if(machine instanceof SingleMachineBlockEntity||machine instanceof EnergyInputHatchBlockEntity
                || machine instanceof EnergyOutputHatchBlockEntity)return true;
        if(machine instanceof dev.oriontech.neoforge.diode.DiodeBlockEntity diode)return diode.connects(side);
        if(machine instanceof dev.oriontech.neoforge.grid.PrecisionEnergyRegulator.Unit unit)return unit.connects(side);
        if(machine instanceof TransformerBlockEntity transformer)return !transformer.adjacentTransformer()
                &&side==transformer.input()&&transformer.input()!=transformer.output();
        return false;
    }
}
