package dev.oriontech.neoforge.registry;
import dev.gridengineering.block.*;
import dev.gridengineering.item.WireBlockItem;
import dev.gridengineering.wire.WireDefinition;
import dev.oriontech.neoforge.material.MetalTints;
import dev.oriontech.neoforge.wire.AdvancedWireBlock;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.*;
import java.util.*;
public final class ModAdvancedWires {
 public record Material(String id,int tint,WireDefinition definition){}
 // 피복 알루미늄/텅스텐은0.2%, 무피복 칸탈0.5%·그래핀0.3%. GE 무피복10배 보정을 기준 정의에 반영한다. 그래핀은 screen 합성 텍스처를 사용하므로 전선 색상은 흰색이다.
 public static final List<Material> MATERIALS=List.of(
  material("aluminum",MetalTints.ALUMINUM,"EV",1,2000),material("tungsten",MetalTints.TUNGSTEN,"IV",1,2000),material("kanthal",MetalTints.KANTHAL,"HV",4,500),material("nichrome",MetalTints.NICHROME,"HV",2,100),material("graphene",0xFFFFFFFF,"IV",2,300),
  material("niobium_titanium",MetalTints.NIOBIUM_TITANIUM,"LuV",2,2000),
  material("rhodium_platinum",MetalTints.RHODIUM_PLATINUM,"LuV",1,2000),
  superconductor("lead_tin_bismuth_alloy",MetalTints.LEAD_TIN_BISMUTH_ALLOY,"LV"),
  superconductor("molybdenum_carbide",MetalTints.MOLYBDENUM_CARBIDE,"MV"),
  superconductor("vanadium_silicide",MetalTints.VANADIUM_SILICIDE,"HV"),
  superconductor("magnesium_diboride",MetalTints.MAGNESIUM_DIBORIDE,"EV"));
 public record Wire(Material material,WireGauge gauge,WireCoating coating,DeferredBlock<AdvancedWireBlock> block,DeferredItem<WireBlockItem> item){}
 public static final List<Wire> WIRES=create();
 private static Material material(String id,int color,String tier,int amps,int loss){return new Material(id,color,new WireDefinition(ResourceLocation.parse("orionstech:"+id),id,tier,amps,loss,color&0xFFFFFF));}
 private static Material superconductor(String id,int color,String tier){
  return new Material(id,color,new WireDefinition(ResourceLocation.parse("orionstech:"+id),id,tier,4,0,color&0xFFFFFF,false,1,false,"",true));
 }
 private static List<Wire> create(){var result=new ArrayList<Wire>();for(var material:MATERIALS)for(var gauge:WireGauge.values())for(var coating:WireCoating.values()){
  if(material.definition().superconducting()&&coating!=WireCoating.BARE)continue;
  String id=coating.idPrefix()+material.id()+"_wire"+gauge.suffix();var block=ModBlocks.BLOCKS.register(id,()->new AdvancedWireBlock(BlockBehaviour.Properties.of().strength(.5F).sound(SoundType.METAL).noOcclusion(),gauge,coating,material.definition()));var item=ModItems.ITEMS.register(id,()->new WireBlockItem(block.get(),new Item.Properties()));result.add(new Wire(material,gauge,coating,block,item));
 }return List.copyOf(result);}
 public static void initialize(){}
 private ModAdvancedWires(){}
}
