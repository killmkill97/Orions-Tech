package dev.oriontech.neoforge.wire;
import dev.gridengineering.block.*;
import dev.gridengineering.wire.WireDefinition;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.*;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import java.util.List;
/** 새 재질도 GE의 굵기·피복·전압·전류 계산 경로를 사용한다. */
public final class AdvancedWireBlock extends WireBlock {
 private final WireDefinition definition;
 public AdvancedWireBlock(Properties properties,WireGauge gauge,WireCoating coating,WireDefinition definition){super(properties,WireMaterial.COPPER,gauge,coating);this.definition=definition;}
 public WireDefinition definition(){return definition;}
 @Override public long maxAmps(){return definition.maxAmps(gauge().millimeters());}
 @Override public long maxAmps(BlockGetter level,BlockPos pos){return maxAmps();}
 @Override public long maxAmps(ItemStack stack){return maxAmps();}
 @Override public long lossPerMeterPerAmpPpm(){return definition.superconducting()?0:coating().applyLossMultiplier(definition.lossPerMeterPerAmpPpm());}
 @Override public long lossPerMeterPerAmpPpm(BlockGetter level,BlockPos pos){return lossPerMeterPerAmpPpm();}
 @Override public long lossPerMeterPerAmpPpm(ItemStack stack){return lossPerMeterPerAmpPpm();}
 @Override public long ratedVoltage(){return definition.ratedVoltage();}
 @Override public long ratedVoltage(BlockGetter level,BlockPos pos){return ratedVoltage();}
 @Override public String voltageTierName(){return definition.voltageTierName();}
 @Override public String voltageTierName(BlockGetter level,BlockPos pos){return voltageTierName();}
 @Override public int tintColor(){return definition.color();}
 @Override public int tintColor(BlockGetter level,BlockPos pos){return tintColor();}
 @Override public int tintColor(ItemStack stack){return tintColor();}
 @Override public MutableComponent displayName(){return Component.translatable(getDescriptionId());}
 @Override public MutableComponent displayName(ItemStack stack){return displayName();}
 @Override public MutableComponent displayName(BlockGetter level,BlockPos pos){return displayName();}
 @Override public void appendHoverText(ItemStack stack,Item.TooltipContext context,List<Component> lines,TooltipFlag flag){
  int start=lines.size();
  super.appendHoverText(stack,context,lines,flag);
  if(!definition.superconducting())return;
  var label=Component.translatable("tooltip.orionstech.wire.superconductor",voltageTierName()).withStyle(ChatFormatting.LIGHT_PURPLE);
  for(int i=start;i<lines.size();i++){
   if(lines.get(i).getContents() instanceof TranslatableContents text&&text.getKey().equals("tooltip.gridengineering.wire.loss")){
    lines.set(i,label);
    return;
   }
  }
  lines.add(label);
 }
}
