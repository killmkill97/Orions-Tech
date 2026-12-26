package dev.oriontech.neoforge.redstone;

import dev.oriontech.neoforge.block.SingleMachineBlock;
import dev.oriontech.neoforge.machine.SingleMachineBlockEntity;
import dev.oriontech.neoforge.tool.MachineWorkControl;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import static dev.oriontech.neoforge.redstone.Control.Reason.*;

public final class ControlFaces {
    private static final Direction[] SIDES=Direction.values();
    private final BlockEntity host;
    private final Control[] ports=new Control[6];
    public final PowerSample input=new PowerSample();
    public boolean paused;

    public ControlFaces(BlockEntity host){this.host=host;}
    private int local(Direction side){
        if(side.getAxis().isHorizontal()){
            var front=host.getBlockState().getValue(SingleMachineBlock.FACING);
            for(var d=Direction.NORTH;d!=front;d=d.getClockWise())side=side.getCounterClockWise();
        }
        return side.ordinal();
    }
    public Control get(Direction side){return ports[local(side)];}
    public void set(Direction side,Control control){ports[local(side)]=control;}
    public void expandReactorInputs() {
        for (var port : ports) {
            if (port == null) continue;
            var stock = port.stock();
            for (int i = 0; i < StockRules.SIZE; i++) {
                var rule = stock.get(i);
                if (rule == null || rule.fluid() || rule.slot() < 2) continue;
                stock.set(i, new StockRules.Rule(false, rule.id(), rule.slot() + 1, rule.reverse(), rule.start(), rule.stop()));
            }
        }
    }
    public void restoreMixerLayout() {
        for (var port : ports) {
            if (port == null) continue;
            var stock = port.stock();
            for (int i = 0; i < StockRules.SIZE; i++) {
                var rule = stock.get(i);
                if (rule == null || !rule.fluid() || rule.slot() < 2) continue;
                // Only the former output has a counterpart in the two-input layout.
                stock.set(i, rule.slot() == 4
                        ? new StockRules.Rule(true, rule.id(), 2, rule.reverse(), rule.start(), rule.stop()) : null);
            }
        }
    }
    public int mask(){
        int mask=0;
        for(var side:SIDES)if(ports[side.ordinal()]!=null)mask|=1<<side.ordinal();
        return mask;
    }
    public void restoreMask(int mask){
        for(var side:SIDES)ports[side.ordinal()]=(mask&1<<side.ordinal())!=0?new Control():null;
    }
    public void sampleInput(){
        paused=false;
        var level=host.getLevel();
        for(var side:SIDES){
            var port=get(side);
            if(port==null || !port.settings().input())continue;
            var p=host.getBlockPos().relative(side);
            if(level.hasChunkAt(p) && level.getSignal(p,side)>0){paused=true;break;}
        }
    }
    public void publish(boolean active,long consumed){
        var machine=(SingleMachineBlockEntity)host;
        Control.Reason reason=active ? null : switch(machine.status()){
            case 1 -> ENERGY;
            case 2 -> OUTPUT_FULL;
            case 3 -> VOLTAGE;
            case 4 -> MELTING;
            case 5 -> CATALYST;
            case 6 -> MachineWorkControl.manual(machine)?MANUAL:REDSTONE;
            case 7 -> FILTER;
            default -> null;
        };
        int percent=active && machine.effectiveDuration()==0 ? 100 : Control.Sample.percent(machine.progress(),machine.effectiveDuration());
        var level=machine.getLevel();
        var sample=new Control.Sample(active,reason,percent,consumed,input.previous(level.getGameTime()),0,machine.energy());
        publish(sample);
    }
    public void publish(Control.Sample sample){
        var sensors=ControlSensors.of(host);
        boolean changed=false;
        for(var port:ports)if(port!=null){
            changed|=port.update(sample,sensors);
            changed|=port.updateStock(host);
        }
        if(changed){
            host.setChanged();
            host.getLevel().updateNeighborsAt(host.getBlockPos(),host.getBlockState().getBlock());
        }
    }
    public void storageChanged(){
        boolean changed=false;
        for(var port:ports)if(port!=null)changed|=port.updateStock(host);
        if(changed)host.getLevel().updateNeighborsAt(host.getBlockPos(),host.getBlockState().getBlock());
    }
    public CompoundTag save(){
        var tag=new CompoundTag();
        for(var side:SIDES)if(ports[side.ordinal()]!=null)tag.put(side.getName(),ports[side.ordinal()].save());
        return tag;
    }
    public static ControlFaces load(BlockEntity host,CompoundTag tag){
        var faces=new ControlFaces(host);
        for(var side:SIDES)if(side!=Direction.NORTH && tag.contains(side.getName()))
            faces.ports[side.ordinal()]=Control.load(tag.getCompound(side.getName()));
        return faces.mask()==0?null:faces;
    }
}
