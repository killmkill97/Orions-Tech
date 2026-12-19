package dev.oriontech.neoforge.registry;
import dev.oriontech.neoforge.block.*;
import dev.oriontech.neoforge.generator.*;
import dev.oriontech.neoforge.machine.*;
import dev.oriontech.neoforge.material.MetalTints;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.*;
import java.util.*;

/** EV·IV·LuV는 기존 처리·전력·방향·GUI 구현을 공유한다. */
public final class ModUpperTiers {
 public record Casing(PowerTier tier,DeferredBlock<Block> block,DeferredItem<BlockItem> item,DeferredBlock<MachineHullBlock> hull,DeferredItem<BlockItem> hullItem){}
 public record Machine(PowerTier tier,MachineKind kind,DeferredBlock<SingleMachineBlock> block,DeferredItem<BlockItem> item){}
 public record Part(PowerTier tier,String kind,DeferredItem<Item> item){}
 public record Generator(PowerTier tier,ResourceLocation kind,DeferredBlock<GeneratorBlock> block,DeferredItem<BlockItem> item){}
 public static final List<PowerTier> TIERS=List.of(PowerTier.EV,PowerTier.IV,PowerTier.LUV);
 public static final List<Casing> CASINGS=new ArrayList<>();public static final List<Machine> MACHINES=new ArrayList<>();public static final List<Part> PARTS=new ArrayList<>();public static final List<Generator> GENERATORS=new ArrayList<>();
 static {for(var tier:TIERS){String prefix=tier.name().toLowerCase(Locale.ROOT)+"_";
  var casing=ModBlocks.BLOCKS.register(prefix+"casing",()->new Block(properties()));var casingItem=ModItems.ITEMS.register(prefix+"casing",()->new BlockItem(casing.get(),new Item.Properties()));
  var hull=ModBlocks.BLOCKS.register(prefix+"hull",()->new MachineHullBlock(properties()));var hullItem=ModItems.ITEMS.register(prefix+"hull",()->new BlockItem(hull.get(),new Item.Properties()));CASINGS.add(new Casing(tier,casing,casingItem,hull,hullItem));
  for(var kind:MachineKind.values()){var block=ModBlocks.BLOCKS.register(prefix+kind.id(),()->new SingleMachineBlock(properties().lightLevel(s->s.getValue(SingleMachineBlock.ACTIVE)?7:0),kind,tier));var item=ModItems.ITEMS.register(prefix+kind.id(),()->new BlockItem(block.get(),new Item.Properties()));MACHINES.add(new Machine(tier,kind,block,item));}
  for(String kind:List.of("motor","piston","robot_arm","conveyor","emitter"))PARTS.add(new Part(tier,kind,ModItems.ITEMS.registerSimpleItem(prefix+kind)));
  for(var kind:List.of(ModGenerators.STEAM_TURBINE,ModGenerators.GAS_TURBINE,ModGenerators.COMBUSTION_GENERATOR)){var block=ModBlocks.BLOCKS.register(prefix+kind.getPath(),()->new GeneratorBlock(properties(),tier,kind));var item=ModItems.ITEMS.register(prefix+kind.getPath(),()->new BlockItem(block.get(),new Item.Properties()));GENERATORS.add(new Generator(tier,kind,block,item));}
 }}
 private static BlockBehaviour.Properties properties(){return BlockBehaviour.Properties.of().strength(3F,6F).sound(SoundType.METAL).requiresCorrectToolForDrops();}
 public static int tint(Part part,int layer){
  if(part.tier()==PowerTier.LUV)return switch(layer){
   case 0->MetalTints.OSMIRIDIUM;
   case 1->MetalTints.SAMARIUM;
   case 2->MetalTints.NIOBIUM_TITANIUM;
   default->0xFFFFFFFF;
  };
  if(part.kind().equals("conveyor")&&layer==1)return 0xFFFFFFFF;
  if(part.kind().equals("emitter")&&layer==2)return part.tier()==PowerTier.EV?0xFF85B85A:0xFFF0F2CE;
  int primary=part.tier()==PowerTier.EV?MetalTints.TITANIUM:MetalTints.TUNGSTEN_STEEL;
  return switch(layer){
   case 0->primary;
   case 1->part.kind().equals("motor")||part.kind().equals("robot_arm")?MetalTints.NEODYMIUM:primary;
   case 2->part.tier()==PowerTier.EV?MetalTints.ALUMINUM:MetalTints.TUNGSTEN;
   default->0xFFFFFFFF;
  };
 }
 public static Machine machine(PowerTier tier,MachineKind kind){return MACHINES.stream().filter(m->m.tier()==tier&&m.kind()==kind).findFirst().orElseThrow();}
 public static void initialize(){}
 private ModUpperTiers(){}
}
