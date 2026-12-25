package dev.oriontech.neoforge.distillation;
import dev.kmutliblock.block.MachineControllerBlock;
import dev.kmutliblock.block.entity.*;
import dev.kmutliblock.multiblock.*;
import dev.kmutliblock.recipe.*;
import dev.oriontech.neoforge.ebf.EbfRuntime;
import dev.oriontech.neoforge.machine.PowerTier;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.*;
public final class TowerRuntime {
 public static final ResourceLocation ID=ResourceLocation.parse("orionstech:distillation_tower");
 public static final List<ResourceLocation> FRACTIONATION_FEEDS=List.of(
         ResourceLocation.parse("orionstech:refinery_gas"),ResourceLocation.parse("orionstech:naphtha"),
         ResourceLocation.parse("orionstech:crude_oil"));
 public static boolean modeDependent(MultiblockRecipe recipe){
  return fractionation(recipe)||recipe.fluidInputs().stream().anyMatch(input->FRACTIONATION_FEEDS.contains(input.fluidId()));
 }
 public static boolean fractionation(MultiblockRecipe recipe){
  return recipe.category().equals("hv_fractionation")||recipe.category().equals("ev_fractionation");
 }
 public static boolean fractionation(ApiMachineControllerBlockEntity c){return c.getPersistentData().getBoolean("orionstech_hv_fractionation");}
 public static boolean toggleFractionation(ApiMachineControllerBlockEntity c){
  if(!c.currentRecipeId().isEmpty())return false;
  c.getPersistentData().putBoolean("orionstech_hv_fractionation",!fractionation(c));c.setChanged();return true;
 }
 private record Layout(List<BlockPos> power,Map<Integer,BlockPos> outputs){}
 private static final Map<ApiMachineControllerBlockEntity,Layout> LAYOUTS=new WeakHashMap<>();
 public static boolean owns(ApiMachineControllerBlockEntity c){return ID.equals(c.targetDefinitionId());}
 public static int height(ApiMachineControllerBlockEntity c){
  if(!c.isFormed())return 0;
  var definition=MultiblockDefinitions.get(ID).orElse(null);
  var structure=definition==null?null:definition.structure(c.formedStructureId());
  return structure==null?0:structure.height();
 }
 public static List<EnergyInputHatchBlockEntity> energy(ApiMachineControllerBlockEntity c){
  var out=new ArrayList<EnergyInputHatchBlockEntity>();var l=LAYOUTS.get(c);if(l!=null)for(var p:l.power())if(c.getLevel().hasChunkAt(p)&&c.getLevel().getBlockEntity(p) instanceof EnergyInputHatchBlockEntity h)out.add(h);return out;
 }
 public static int maximum(ApiMachineControllerBlockEntity c){long v=energy(c).stream().mapToLong(h->h.maximumInputVoltage(Direction.NORTH)).max().orElse(0);int tier=0;for(var t:PowerTier.values())if(t.voltage()<=v)tier=t.ordinal();return tier;}
 public static int selected(ApiMachineControllerBlockEntity c){var v=c.getVariable("tower_tier");return v instanceof Number n&&n.intValue()>=0?Math.clamp(n.intValue(),0,maximum(c)):maximum(c);}
 public static int blocked(ApiMachineControllerBlockEntity c,MultiblockRecipe r){
  var l=LAYOUTS.get(c);if(l==null||!c.isFormed())return 1;
  for(int i=0;i<r.fluidOutputs().size();i++){int floor=i+1;var p=l.outputs().get(floor+1);if(p==null)return floor;var h=dev.oriontech.neoforge.me.MeMultiblocks.fluidAt(c.getLevel(),p);if(h==null)return floor;
   var o=r.fluidOutputs().get(i);var stack=new FluidStack(BuiltInRegistries.FLUID.get(o.fluidId()),o.amountMb());if(h.fill(stack,net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE)!=stack.getAmount())return floor;
  }return 0;
 }
 public static boolean allowed(ApiMachineControllerBlockEntity c,MultiblockRecipe r){
  return (!modeDependent(r)||fractionation(r)==fractionation(c))&&canProcess(c,r);
 }
 // Mode is locked at batch start. Saved basic crude batches may predate EV fractionation.
 private static boolean canProcess(ApiMachineControllerBlockEntity c,MultiblockRecipe r){
  return PowerTier.forRecipePower(r.energyPerTick()).ordinal()<=selected(c)&&blocked(c,r)==0;
 }
 public static boolean insert(ApiMachineControllerBlockEntity c,MultiblockRecipe r){
  if(blocked(c,r)!=0)return false;var l=LAYOUTS.get(c);
  for(int i=0;i<r.fluidOutputs().size();i++){var o=r.fluidOutputs().get(i);var h=dev.oriontech.neoforge.me.MeMultiblocks.fluidAt(c.getLevel(),l.outputs().get(i+2));if(h.fill(new FluidStack(BuiltInRegistries.FLUID.get(o.fluidId()),o.amountMb()),net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE)!=o.amountMb())throw new IllegalStateException("Validated tower hatch changed during commit");}return true;
 }
 public static void register(){
  dev.kmutliblock.registry.ApiContent.registerDedicatedController(ID,()->new net.minecraft.world.item.ItemStack(dev.oriontech.neoforge.registry.ModTower.ITEM.get()));
  MultiblockRuntimeBehaviors.register(ID,new MultiblockRuntimeBehavior(){
   @Override public Component validateFormation(ServerLevel level,ApiMachineControllerBlockEntity c,Direction facing,StructureDefinition s){
    LAYOUTS.remove(c);var powers=new ArrayList<BlockPos>();var outputs=new HashMap<Integer,BlockPos>();
    for(int y=0;y<s.height();y++)for(int z=0;z<3;z++)for(int x=0;x<3;x++){
     var p=MultiblockValidator.toWorldPos(c.getBlockPos(),facing,s.controllerOffset(),x,y,z);
     if(!level.hasChunkAt(p))return Component.translatable("message.orionstech.ebf.unloaded");
     if(level.getBlockEntity(p) instanceof MultiblockPart part && !p.equals(c.getBlockPos())){
      if(y==0){if(part.role()==PartRole.ENERGY_INPUT)powers.add(p.immutable());else if(part.role()!=PartRole.FLUID_INPUT)return Component.translatable("message.orionstech.tower.ports");}
      else if(y==s.height()-1||part.role()!=PartRole.FLUID_OUTPUT||outputs.putIfAbsent(y+1,p.immutable())!=null)return Component.translatable("message.orionstech.tower.ports");
     }
    }LAYOUTS.put(c,new Layout(List.copyOf(powers),Map.copyOf(outputs)));dev.oriontech.neoforge.multiblock.MultiblockCamouflage.track(c,s);return null;
   }
   @Override public ProcessingResult beforeRecipeProgress(ServerLevel level,ApiMachineControllerBlockEntity c,MultiblockRecipe r){
    boolean advance=!dev.oriontech.neoforge.tool.MachineWorkControl.paused(c)&&canProcess(c,r)&&EbfRuntime.consumePower(energy(c),EbfRuntime.power(r,selected(c)),true);
    c.setFunctionRecipeEnergyPerTick(0);c.setFunctionRecipeSpeed(advance?EbfRuntime.speed(r,selected(c)):0);return ProcessingResult.CONTINUE;
   }
  });
  MultiblockRecipeCallbacks.registerHook(ResourceLocation.parse("orionstech:tower/start"),(c,l,p,r)->{c.setFunctionRecipeEnergyPerTick(0);c.setFunctionRecipeSpeed(0);});
  MultiblockRecipeCallbacks.registerHook(ResourceLocation.parse("orionstech:tower/tick"),(c,l,p,r)->{if(c.functionRecipeSpeed()==0&&c.getBlockState().getValue(MachineControllerBlock.ACTIVE))l.setBlock(p,c.getBlockState().setValue(MachineControllerBlock.ACTIVE,false),3);});
 }
}
