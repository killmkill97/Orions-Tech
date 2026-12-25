package dev.oriontech.neoforge.redstone;

import dev.kmutliblock.block.entity.*;
import dev.oriontech.neoforge.coke.CokeOvenRuntime;
import dev.oriontech.neoforge.distillation.TowerRuntime;
import dev.oriontech.neoforge.drill.*;
import dev.oriontech.neoforge.ebf.EbfRuntime;
import dev.oriontech.neoforge.largefurnace.LargeFurnaceRuntime;
import dev.oriontech.neoforge.multiblock.*;
import dev.oriontech.neoforge.tool.MachineWorkControl;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import static dev.oriontech.neoforge.redstone.Control.Reason.*;

/** Rebuild the list only on formation checks. A control port never counts as an I/O port. */
public final class ControlGroup {
    private final BlockEntity host;
    private List<ControlHatch.Entity> ports=List.of();
    private List<EnergyInputHatchBlockEntity> power=List.of();
    private long before;
    private boolean worked;
    private int percent;
    public boolean paused;
    public ControlGroup(BlockEntity host){this.host=host;}
    public boolean present(){return !ports.isEmpty();}
    public void bind(List<BlockPos> parts){
        var level=host.getLevel();
        if(parts.isEmpty()){clear();return;}
        List<ControlHatch.Entity> next=new ArrayList<>();
        for(var p:parts)if(level.hasChunkAt(p) && level.getBlockEntity(p) instanceof ControlHatch.Entity h && h.available(host)){
            next.add(h);
            h.bind(host);
        }
        for(var old:ports)if(!next.contains(old))old.release(host,false);
        ports=List.copyOf(next);
        paused=blocked();
        if(present() && host instanceof ApiMachineControllerBlockEntity){
            var inputs=new ArrayList<EnergyInputHatchBlockEntity>();
            var stock=new BusStock();
            for(var p:parts)if(level.hasChunkAt(p)){
                var part=level.getBlockEntity(p);
                if(part instanceof EnergyInputHatchBlockEntity h)inputs.add(h);
                else stock.add(part);
            }
            for(var port:ports)port.buses=stock;
            power=List.copyOf(inputs);
        }else power=List.of();
    }
    public void clear(){detach(false);}
    public void onChunkUnloaded(){detach(true);}
    private void detach(boolean unloading){
        for(var port:ports)port.release(host,unloading);
        ports=List.of();power=List.of();paused=false;
    }
    public boolean blocked(){
        if(ports.isEmpty())return false;
        for(var h:ports)if(h.isRemoved() || h.powered(host))return true;
        return false;
    }
    public void publish(Control.Sample sample){
        for(var port:ports)port.sample(host,sample);
    }
    public void generationStopped(){
        for(var port:ports)if(!port.isRemoved() && port.control.settings().condition().generation()
                && port.control.emitting()){
            port.control.reset();
            port.changed();
        }
    }
    private long energy(){
        long total=0;
        for(var h:power)if(!h.isRemoved())total+=h.storedEnergy();
        return total;
    }
    public void begin(ApiMachineControllerBlockEntity c){
        paused=blocked();
        worked=false;
        percent=switch(c.targetDefinitionId().getPath()){
            case "fluid_drill" -> FluidDrillRuntime.progressPercent(c);
            case "mineral_drill","large_mineral_drill" -> MineralDrillRuntime.progressPercent(c);
            case "large_furnace" -> LargeFurnaceRuntime.progressPercent(c);
            default -> Control.Sample.percent(c.processProgress(),c.processTime());
        };
        before=energy();
    }
    public void progress(int value,int duration){
        if(!present())return;
        worked=true;
        percent=Control.Sample.percent(value,duration);
    }
    public void finish(ApiMachineControllerBlockEntity c){
        long stored=energy(),input=0;
        for(var h:power)if(!h.isRemoved())input+=h.redstoneInput();
        Control.Reason reason=null;
        if(!worked && needsReason()){
            if(MachineWorkControl.manual(c))reason=MANUAL;
            else if(paused)reason=REDSTONE;
            else reason=reason(c);
        }
        int generated = c.turbine == null ? 0 : c.turbine.generation();
        int base = c.turbine instanceof dev.oriontech.neoforge.turbine.LargeCombustionTurbine turbine
                ? turbine.baseGeneration() : generated;
        publish(new Control.Sample(worked,reason,percent,Math.max(0,before-stored),input,generated,stored,generated,base));
    }
    private boolean needsReason(){
        for(var port:ports){
            var settings=port.control.settings();
            if(!settings.input() && (settings.condition()==Control.Condition.IDLE || settings.condition()==Control.Condition.STOPPED))return true;
        }
        return false;
    }
    private Control.Reason reason(ApiMachineControllerBlockEntity c){
        return switch(c.targetDefinitionId().getPath()){
            case "large_gas_turbine", "large_combustion_generator" -> c.turbine != null && c.turbine.status() ==
                    dev.oriontech.neoforge.turbine.LargeTurbine.Status.FULL ? OUTPUT_FULL : null;
            case "air_compressor" -> c.compressor!=null && c.compressor.status==dev.oriontech.neoforge.pressure.AirCompressor.LOW_POWER ? ENERGY : null;
            case "fluid_drill" -> drill(FluidDrillRuntime.status(c));
            case "mineral_drill","large_mineral_drill" -> drill(MineralDrillRuntime.status(c));
            case "large_furnace" -> switch(LargeFurnaceRuntime.status(c)){
                case 3 -> OUTPUT_FULL; case 4 -> ENERGY; case 6 -> VOLTAGE; default -> null;
            };
            case "steam_furnace" -> switch(SteamFurnaceRuntime.displayState(c).reason()){
                case STEAM,STEAM_AND_OUTPUT -> STEAM; case OUTPUT_FULL -> OUTPUT_FULL; default -> null;
            };
            case "coke_oven" -> switch(CokeOvenRuntime.status(c)){
                case 3 -> ITEM_FULL; case 4 -> FLUID_FULL; default -> null;
            };
            case "distillation_tower" -> {
                var recipe=EbfRuntime.current(c);
                if(recipe==null)yield null;
                if(TowerRuntime.blocked(c,recipe)>0)yield FLUID_FULL;
                if(dev.oriontech.neoforge.machine.PowerTier.forRecipePower(recipe.energyPerTick()).ordinal()>TowerRuntime.selected(c))yield VOLTAGE;
                yield ENERGY;
            }
            default -> switch(EbfRuntime.owns(c)?EbfRuntime.status(c):RecipeMultiblockOverclockRuntime.status(c)){
                case 3 -> COIL; case 4 -> VOLTAGE; case 5 -> ENERGY; case 6 -> OUTPUT_FULL; default -> null;
            };
        };
    }
    private static Control.Reason drill(int status){
        return switch(status){
            case 3 -> DEPOSIT; case 4 -> VOLTAGE; case 5 -> ENERGY; case 6 -> OUTPUT_FULL;
            case 8 -> DIMENSION; case 9 -> MISSING_ORE; default -> null;
        };
    }
}
