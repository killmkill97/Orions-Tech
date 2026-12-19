package dev.oriontech.neoforge.registry;
import dev.oriontech.neoforge.block.*;
import dev.oriontech.neoforge.machine.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.*;
import java.util.*;

/** HV 본체도 기존 단일 기계의 처리·메뉴·전력·필터 구현을 공유한다. */
public final class ModHvMachines {
 public record Machine(MachineKind kind,DeferredBlock<SingleMachineBlock> block,DeferredItem<BlockItem> item){}
 public static final DeferredBlock<Block> CASING=ModBlocks.BLOCKS.register("hv_casing",()->new Block(properties()));
 public static final DeferredBlock<MachineHullBlock> HULL=ModBlocks.BLOCKS.register("hv_hull",()->new MachineHullBlock(properties()));
 public static final DeferredItem<BlockItem> CASING_ITEM=ModItems.ITEMS.register("hv_casing",()->new BlockItem(CASING.get(),new Item.Properties()));
 public static final DeferredItem<BlockItem> HULL_ITEM=ModItems.ITEMS.register("hv_hull",()->new BlockItem(HULL.get(),new Item.Properties()));
 public static final List<Machine> MACHINES=machines();
 private static List<Machine> machines(){var list=new ArrayList<Machine>();for(var kind:MachineKind.values()){
  if(kind==MachineKind.DISASSEMBLER)continue;
  var block=ModBlocks.BLOCKS.register("hv_"+kind.id(),()->new SingleMachineBlock(properties().lightLevel(state->state.getValue(SingleMachineBlock.ACTIVE)?7:0),kind,PowerTier.HV));
  var item=ModItems.ITEMS.register("hv_"+kind.id(),()->new BlockItem(block.get(),new Item.Properties()));list.add(new Machine(kind,block,item));
 }return List.copyOf(list);}
 private static BlockBehaviour.Properties properties(){return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops();}
 public static Machine machine(MachineKind kind){return MACHINES.stream().filter(m->m.kind()==kind).findFirst().orElseThrow();}
 public static void initialize(){}
 private ModHvMachines(){}
}
