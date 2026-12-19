package dev.oriontech.neoforge.registry;

import dev.oriontech.neoforge.block.*;
import dev.oriontech.neoforge.machine.*;
import dev.oriontech.neoforge.material.MetalTints;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.*;
import java.util.*;

/** MV 등록만 추가하고 실행/메뉴/전력 처리는 기존 단일 기계 구현을 공유한다. */
public final class ModMvMachines {
    public enum PartKind {
        MOTOR("motor"),PISTON("piston"),ROBOT_ARM("robot_arm"),CONVEYOR("conveyor"),EMITTER("emitter");
        private final String id;PartKind(String id){this.id=id;}public String id(){return id;}
    }
    public record Machine(MachineKind kind,DeferredBlock<SingleMachineBlock> block,DeferredItem<BlockItem> item){}
    public record Part(PartKind kind,DeferredItem<Item> item){}
    public static final int EMERALD=0xFF50C878;
    public static final DeferredBlock<Block> CASING=ModBlocks.BLOCKS.register("mv_casing",()->new Block(properties()));
    public static final DeferredBlock<MachineHullBlock> HULL=ModBlocks.BLOCKS.register("mv_hull",()->new MachineHullBlock(properties()));
    public static final DeferredItem<BlockItem> CASING_ITEM=ModItems.ITEMS.register("mv_casing",()->new BlockItem(CASING.get(),new Item.Properties()));
    public static final DeferredItem<BlockItem> HULL_ITEM=ModItems.ITEMS.register("mv_hull",()->new BlockItem(HULL.get(),new Item.Properties()));
    public static final List<Machine> MACHINES=machines();
    public static final List<Part> PARTS=parts();
    private static List<Machine> machines(){
        var result=new ArrayList<Machine>();for(var kind:MachineKind.values()){ if(kind==MachineKind.ORE_CONCENTRATOR||kind==MachineKind.DISASSEMBLER)continue;
            var block=ModBlocks.BLOCKS.register("mv_"+kind.id(),()->new SingleMachineBlock(properties().lightLevel(state->state.getValue(SingleMachineBlock.ACTIVE)?7:0),kind,PowerTier.MV));
            var item=ModItems.ITEMS.register("mv_"+kind.id(),()->new BlockItem(block.get(),new Item.Properties()));result.add(new Machine(kind,block,item));
        }return List.copyOf(result);
    }
    private static List<Part> parts(){var result=new ArrayList<Part>();for(var kind:PartKind.values())result.add(new Part(kind,ModItems.ITEMS.registerSimpleItem("mv_"+kind.id())));return List.copyOf(result);}
    private static BlockBehaviour.Properties properties(){return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops();}
    public static int tint(PartKind part,int layer){
        if(part==PartKind.CONVEYOR&&layer==1)return 0xFFFFFFFF;
        if(part==PartKind.EMITTER&&layer==2)return EMERALD;
        return switch(layer){case 0->MetalTints.ALUMINUM;case 1->MetalTints.STEEL;case 2->MetalTints.CUPRONICKEL;default->0xFFFFFFFF;};
    }
    public static Machine machine(MachineKind kind){return MACHINES.stream().filter(m->m.kind()==kind).findFirst().orElseThrow();}
    public static void initialize(){}
    private ModMvMachines(){}
}
