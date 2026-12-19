package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.tool.MachineToolItem;
import dev.oriontech.neoforge.material.MetalTints;
import net.neoforged.neoforge.registries.DeferredItem;
import java.util.List;

public final class ModMachineTools {
    public record Material(String id,int durability,float speed,int tint,DeferredItem<MachineToolItem> wrench,
                           DeferredItem<MachineToolItem> hammer,DeferredItem<MachineToolItem> wireCutter){}
    public static final List<Material> MATERIALS=List.of(
        register("iron",256,12,MetalTints.IRON),
        register("steel",1024,24,MetalTints.STEEL),
        register("aluminum",512,48,MetalTints.ALUMINUM),
        register("stainless_steel",2048,64,MetalTints.STAINLESS_STEEL),
        register("titanium",4096,96,MetalTints.TITANIUM),
        register("tungsten_steel",8192,64,MetalTints.TUNGSTEN_STEEL));
    private static Material register(String id,int durability,float speed,int tint){
        var wrench=ModItems.ITEMS.register(id+"_wrench",()->new MachineToolItem(MachineToolItem.Kind.WRENCH,durability,speed));
        var hammer=ModItems.ITEMS.register(id+"_hammer",()->new MachineToolItem(MachineToolItem.Kind.HAMMER,durability,speed));
        var wireCutter=ModItems.ITEMS.register(id+"_wire_cutter",()->new MachineToolItem(MachineToolItem.Kind.WIRE_CUTTER,durability,speed));
        return new Material(id,durability,speed,tint,wrench,hammer,wireCutter);
    }
    public static void initialize(){}
    private ModMachineTools(){}
}
