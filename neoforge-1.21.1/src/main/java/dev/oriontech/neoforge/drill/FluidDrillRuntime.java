package dev.oriontech.neoforge.drill;

import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.*;
import dev.kmutliblock.multiblock.*;
import dev.oriontech.neoforge.ebf.EbfRuntime;
import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.machine.PerfectOverclock;
import dev.oriontech.neoforge.registry.ModFluidDrill;
import dev.oriontech.neoforge.tool.MachineWorkControl;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.*;

/** 매장층은 형성 시 조회하며 배치는 서버에서 저장하고 처리한다. */
public final class FluidDrillRuntime {
 public static final ResourceLocation ID=ResourceLocation.parse("orionstech:fluid_drill");
 public static final int AMOUNT=1000,BASE_DURATION=100,BASE_POWER=64,MIN_TIER=PowerTier.MV.ordinal();
 private static final String BATCH="orionstech:fluid_drill_batch",TIER="orionstech:fluid_drill_tier";
 private record Layout(List<BlockPos> ports,BlockPos center,ResourceLocation fluid){}
 private static final Map<ApiMachineControllerBlockEntity,Layout> LAYOUTS=new WeakHashMap<>();
 public static boolean owns(ApiMachineControllerBlockEntity c){return ID.equals(c.targetDefinitionId());}
 public static long power(int tier){ return PerfectOverclock.power(BASE_POWER, MIN_TIER, tier); }
 public static int duration(int tier){ return PerfectOverclock.duration(BASE_DURATION, MIN_TIER, tier); }
 public static void register(){
  dev.kmutliblock.registry.ApiContent.registerDedicatedController(ID,()->new ItemStack(ModFluidDrill.ITEM.get()));
  MultiblockRuntimeBehaviors.register(ID,new MultiblockRuntimeBehavior(){
   @Override public Component validateFormation(ServerLevel level,ApiMachineControllerBlockEntity c,Direction facing,StructureDefinition s){
    LAYOUTS.remove(c);var ports=new ArrayList<BlockPos>();int casings=0;
    for(int y=0;y<s.height();y++)for(int z=0;z<s.depth();z++)for(int x=0;x<s.width();x++){
     char key=s.keyAt(x,y,z);if(key==' '||key=='#')continue;
     var p=MultiblockValidator.toWorldPos(c.getBlockPos(),facing,s.controllerOffset(),x,y,z);
     if(!level.hasChunkAt(p))return Component.translatable("message.orionstech.ebf.unloaded");
     if(BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).equals(ResourceLocation.parse("orionstech:aluminum_solid_casing")))casings++;
     if(level.getBlockEntity(p) instanceof MultiblockPart part){
      if(y!=0||key!='C'||!(part instanceof EnergyInputHatchBlockEntity||part.role()==PartRole.FLUID_OUTPUT&&(part instanceof FluidHatchBlockEntity||part instanceof dev.oriontech.neoforge.me.MeDeviceEntity)))return Component.translatable("message.orionstech.fluid_drill.ports");
      ports.add(p.immutable());
     }
    }
    if(casings<5)return Component.translatable("message.orionstech.fluid_drill.casings",casings);
    var center=MultiblockValidator.toWorldPos(c.getBlockPos(),facing,s.controllerOffset(),1,0,1);
    var fluid=level.dimension().equals(Level.OVERWORLD)?FluidDepositData.get(level).query(level.getSeed(),center.getX()>>4,center.getZ()>>4):null;
    LAYOUTS.put(c,new Layout(List.copyOf(ports),center,fluid));
    dev.oriontech.neoforge.multiblock.MultiblockCamouflage.track(c,s,ResourceLocation.parse("orionstech:aluminum_solid_casing"));return null;
   }
  });
 }
 private static List<EnergyInputHatchBlockEntity> energy(ApiMachineControllerBlockEntity c){
  var out=new ArrayList<EnergyInputHatchBlockEntity>();var l=LAYOUTS.get(c);
  if(l!=null)for(var p:l.ports())if(c.getLevel().hasChunkAt(p)&&c.getLevel().getBlockEntity(p) instanceof EnergyInputHatchBlockEntity h&&!h.isRemoved())out.add(h);return out;
 }
 private static List<net.neoforged.neoforge.fluids.capability.IFluidHandler> outputs(ApiMachineControllerBlockEntity c){
  var out=new ArrayList<FluidHatchBlockEntity>();var l=LAYOUTS.get(c);
  if(l!=null)for(var p:l.ports())if(c.getLevel().hasChunkAt(p)&&c.getLevel().getBlockEntity(p) instanceof FluidHatchBlockEntity h&&h.role()==PartRole.FLUID_OUTPUT&&!h.isRemoved())out.add(h);return dev.oriontech.neoforge.me.MePorts.fluids(c,PartRole.FLUID_OUTPUT,out);
 }
 public static int maximum(ApiMachineControllerBlockEntity c){return DrillPower.maximum(energy(c).stream().mapToLong(h->h.maximumInputVoltage(Direction.NORTH)).max().orElse(0));}
 public static int selected(ApiMachineControllerBlockEntity c){int max=maximum(c);return max<MIN_TIER?-1:c.getPersistentData().contains(TIER)?Math.clamp(c.getPersistentData().getInt(TIER),MIN_TIER,max):max;}
 public static boolean select(ApiMachineControllerBlockEntity c,int tier){if(tier<MIN_TIER||tier>maximum(c))return false;c.getPersistentData().putInt(TIER,tier);c.setChanged();return true;}
 public static BlockPos center(ApiMachineControllerBlockEntity c){var l=LAYOUTS.get(c);return l==null?c.getBlockPos():l.center();}
 public static ResourceLocation deposit(ApiMachineControllerBlockEntity c){var l=LAYOUTS.get(c);return l==null?null:l.fluid();}
 private static CompoundTag batch(ApiMachineControllerBlockEntity c){return c.getPersistentData().contains(BATCH)?c.getPersistentData().getCompound(BATCH):null;}
 private static FluidStack output(CompoundTag tag){
  if(tag==null)return FluidStack.EMPTY;var id=ResourceLocation.tryParse(tag.getString("fluid"));if(id==null||!BuiltInRegistries.FLUID.containsKey(id))return FluidStack.EMPTY;
  var fluid=BuiltInRegistries.FLUID.get(id);return fluid==net.minecraft.world.level.material.Fluids.EMPTY?FluidStack.EMPTY:new FluidStack(fluid,AMOUNT);
 }
 /** 전체 출력 공간을 먼저 확인한 뒤 같은 서버 틱에서 확정한다. */
 public static boolean transfer(List<FluidHatchBlockEntity> hatches,FluidStack stack,boolean execute){return transferPorts(hatches.stream().map(FluidHatchBlockEntity::getFluidHandler).toList(),stack,execute);}
 private static boolean transferPorts(List<net.neoforged.neoforge.fluids.capability.IFluidHandler> hatches,FluidStack stack,boolean execute){
  if(stack.isEmpty())return false;int remaining=stack.getAmount();
  for(var h:hatches){remaining-=h.fill(stack.copyWithAmount(remaining),net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE);if(remaining==0)break;}if(remaining!=0)return false;
  if(execute){remaining=stack.getAmount();for(var h:hatches){remaining-=h.fill(stack.copyWithAmount(remaining),net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);if(remaining==0)break;}if(remaining!=0)throw new IllegalStateException("Drill hatch capacity changed during commit");}return true;
 }
 private static void active(ApiMachineControllerBlockEntity c,boolean value){
  var l=c.getLevel();if(l==null||!l.hasChunkAt(c.getBlockPos())||l.getBlockEntity(c.getBlockPos())!=c)return;var state=l.getBlockState(c.getBlockPos());
  if(state.getBlock()==c.getBlockState().getBlock()&&state.getValue(MachineControllerBlock.ACTIVE)!=value)l.setBlock(c.getBlockPos(),state.setValue(MachineControllerBlock.ACTIVE,value),3);
 }
 public static void cancel(ApiMachineControllerBlockEntity c){if(c.getPersistentData().contains(BATCH)){c.getPersistentData().remove(BATCH);c.setChanged();}active(c,false);}
 public static void afterStructureCheck(ApiMachineControllerBlockEntity c){if(owns(c)&&!c.isFormed()){cancel(c);LAYOUTS.remove(c);}}
 public static void tick(ApiMachineControllerBlockEntity c,ServerLevel level){
  if(!c.isFormed()){cancel(c);return;}if(MachineWorkControl.paused(c)){active(c,false);return;}
  var fluid=deposit(c);var p=center(c);var batch=batch(c);int selected=selected(c);var hatches=energy(c);var outputs=outputs(c);
  if(batch!=null&&(fluid==null||!fluid.toString().equals(batch.getString("fluid"))||batch.getInt("chunk_x")!=(p.getX()>>4)||batch.getInt("chunk_z")!=(p.getZ()>>4))){cancel(c);batch=null;}
  if(fluid==null||selected<MIN_TIER){active(c,false);return;}
  if(batch==null){
   var result=new FluidStack(BuiltInRegistries.FLUID.get(fluid),AMOUNT);
   if(!transferPorts(outputs,result,false)||!EbfRuntime.consumePower(hatches,power(selected),false)){active(c,false);return;}
   batch=new CompoundTag();batch.putString("fluid",fluid.toString());batch.putInt("tier",selected);batch.putInt("duration",duration(selected));batch.putInt("progress",0);
   batch.putInt("chunk_x",p.getX()>>4);batch.putInt("chunk_z",p.getZ()>>4);c.getPersistentData().put(BATCH,batch);c.setChanged();
  }
  var result=output(batch);int tier=batch.getInt("tier");
  if(tier<MIN_TIER||tier>maximum(c)||!transferPorts(outputs,result,false)||!EbfRuntime.consumePower(hatches,power(tier),true)){active(c,false);return;}
  int progress=batch.getInt("progress")+1;batch.putInt("progress",progress);c.recordControlProgress(progress,batch.getInt("duration"));c.setChanged();active(c,true);
  if(progress>=batch.getInt("duration")){if(!transferPorts(outputs,result,true))throw new IllegalStateException("Drill output changed within tick");c.getPersistentData().remove(BATCH);c.setChanged();}
 }
 public static int progressPercent(ApiMachineControllerBlockEntity c){
        var current=batch(c);
        if(current==null)return 0;
        var data=current;
        return dev.oriontech.neoforge.redstone.Control.Sample.percent(data.getInt("progress"),data.getInt("duration"));
    }
    public static int status(ApiMachineControllerBlockEntity c){
  if(!c.isFormed())return 2;if(MachineWorkControl.paused(c))return 7;if(!c.getLevel().dimension().equals(Level.OVERWORLD))return 8;
  var fluid=deposit(c);if(fluid==null)return 3;var tag=batch(c);int tier=tag==null?selected(c):tag.getInt("tier");
  if(tier<MIN_TIER||tier>maximum(c))return 4;
  var result=tag==null?new FluidStack(BuiltInRegistries.FLUID.get(fluid),AMOUNT):output(tag);if(!transferPorts(outputs(c),result,false))return 6;
  if(!EbfRuntime.consumePower(energy(c),power(tier),false))return 5;return tag==null?0:1;
 }
 public static int[] view(ApiMachineControllerBlockEntity c){
  var fluid=deposit(c);var b=batch(c);int chosen=selected(c),tier=b==null?chosen:b.getInt("tier");long power=tier<MIN_TIER?0:power(tier);var pos=center(c);
  return new int[]{c.isFormed()?1:0,b==null?0:b.getInt("progress"),b==null?(chosen<MIN_TIER?0:duration(chosen)):b.getInt("duration"),chosen,maximum(c),status(c),
   fluid==null?0:BuiltInRegistries.FLUID.getId(BuiltInRegistries.FLUID.get(fluid)),-1,AMOUNT,(int)power,(int)(power>>>32),pos.getX()>>4,pos.getZ()>>4,tier,0};
 }
 public static long storedEnergy(ApiMachineControllerBlockEntity c){long total=0;for(var h:energy(c))total=h.storedEnergy()>Long.MAX_VALUE-total?Long.MAX_VALUE:total+h.storedEnergy();return total;}
 private FluidDrillRuntime(){}
}


