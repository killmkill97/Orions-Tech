package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.material.MetalTints;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import java.util.*;

/** HV 단계에서는 기계 본체 없이 기존 레이어를 쓰는 부품5종만 등록한다. */
public final class ModHvParts {
    public record Part(String id,DeferredItem<Item> item){}
    public static final int ENDER_PEARL=0xFF167C70;
    public static final List<Part> PARTS=List.of(part("motor"),part("piston"),part("robot_arm"),part("conveyor"),part("emitter"));
    private static Part part(String id){return new Part(id,ModItems.ITEMS.registerSimpleItem("hv_"+id));}
    public static int tint(String part,int layer){
        if(part.equals("conveyor")&&layer==1)return 0xFFFFFFFF;
        if(part.equals("emitter")&&layer==2)return ENDER_PEARL;
        return switch(layer){case 0->MetalTints.STAINLESS_STEEL;case 1->MetalTints.STEEL;case 2->MetalTints.ELECTRUM;default->0xFFFFFFFF;};
    }
    public static boolean needsCustomWireTint(String path){return path.matches("(?:coated_)?(?:tin|steel|electrum)_wire(?:_\\d+mm)?");}
    public static boolean restoredWire(String path){return needsCustomWireTint(path);}
    public static int wireTint(String path){return path.contains("tin")?MetalTints.TIN:path.contains("electrum")?MetalTints.ELECTRUM:MetalTints.STEEL;}
    public static void initialize(){}
    private ModHvParts(){}
}
