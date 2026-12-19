package dev.oriontech.neoforge.filter;
import dev.oriontech.neoforge.menu.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import java.util.*;
/** Negative IDs keep virtual fluid tanks distinct from real item inventory slots. */
public final class FluidFilterTargets{
    public record Target(int slot,int x,int y,BlockEntity owner,FluidClearTarget tank){}
    public record Point(int slot,int x,int y){}
    public static List<Point> points(AbstractContainerMenu menu){
        var out=new ArrayList<Point>();
        if(menu instanceof SingleMachineMenu m){for(int i=0;i<m.kind().fluidSlots();i++){var p=m.layout().fluid(i);out.add(new Point(i,p.x(),p.y()));}}
        else if(menu instanceof dev.oriontech.neoforge.boiler.BoilerMenu){out.add(new Point(0,60,43));out.add(new Point(1,100,43));}
        else if(menu instanceof dev.oriontech.neoforge.generator.GeneratorMenu)out.add(new Point(0,16,28));
        else if(menu instanceof dev.oriontech.neoforge.tank.FluidTankMenu m){if(!m.creative())out.add(new Point(0,80,28));}
        else if(menu instanceof dev.oriontech.neoforge.pump.PumpMenu||menu instanceof dev.kmutliblock.menu.FluidHatchMenu||menu instanceof dev.oriontech.neoforge.superstorage.SuperTankMenu)out.add(new Point(0,80,28));
        return out;
    }
    public static List<Target> targets(AbstractContainerMenu menu){var out=new ArrayList<Target>();if(menu instanceof FluidClearTarget.Menu provider)for(var p:points(menu)){var t=provider.fluidClearTarget(p.slot);if(t!=null&&t.owner() instanceof BlockEntity be&&!be.isRemoved())out.add(new Target(p.slot,p.x,p.y,be,t));}return out;}
    public static Target find(AbstractContainerMenu menu,int id){if(id>=0)return null;for(var t:targets(menu))if(t.slot==~id)return t;return null;}
    private FluidFilterTargets(){}
}
