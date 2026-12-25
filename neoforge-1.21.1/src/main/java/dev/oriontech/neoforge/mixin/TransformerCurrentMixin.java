package dev.oriontech.neoforge.mixin;
import dev.gridengineering.energy.WireEnergyTransfer;
import dev.oriontech.neoforge.transformer.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.List;
@Mixin(value=WireEnergyTransfer.class,remap=false)
public abstract class TransformerCurrentMixin {
 @Inject(method="sourceProfile",at=@At("RETURN"),remap=false)
 private static void orionstech$markSource(net.minecraft.server.level.ServerLevel level,net.minecraft.core.BlockPos pos,net.minecraft.core.Direction side,dev.gridengineering.energy.PowerEndpoint endpoint,CallbackInfoReturnable<Object> result){
  var source = level.getBlockEntity(pos);
  ((WireSourceView)result.getReturnValue()).orionstech$demandLimited(source instanceof TransformerBlockEntity
          || source instanceof dev.oriontech.neoforge.diode.DiodeBlockEntity
          || source instanceof dev.oriontech.neoforge.grid.PrecisionEnergyRegulator.Unit
          || source instanceof dev.oriontech.neoforge.battery.BatteryBufferBlockEntity
          || source instanceof dev.kmutliblock.block.entity.EnergyOutputHatchBlockEntity
                            || source instanceof dev.oriontech.neoforge.generator.GeneratorBlockEntity generator && generator.usesFractionalOutput());
 }
 @SuppressWarnings("unchecked")
 @Inject(method="failOvercurrentSinkIfNeeded",at=@At("HEAD"),cancellable=true,remap=false)
 private static void orionstech$actualCurrent(List<?> sinks,long[] allocations,long available,@Coerce Object profile,CallbackInfoReturnable<Boolean> result){
  // 일반 발전기→일반 수신기의 기존 GE 규칙은 유지한다.
  var source=(WireSourceView)profile;
  if(!source.orionstech$demandLimited()&&!TransformerCurrentCompatibility.hasTargets())return;
  boolean relevant=source.orionstech$demandLimited();
  for(int i=0;i<allocations.length;i++)if(allocations[i]>0&&TransformerCurrentCompatibility.owns(((WireSinkView)sinks.get(i)).orionstech$endpoint())){relevant=true;break;}
  if(!relevant)return;
  result.setReturnValue(TransformerCurrentCompatibility.fails((List<? extends WireSinkView>)(List<?>)sinks,allocations,available,source.orionstech$voltage(),source.orionstech$amps(),source.orionstech$demandLimited()));
 }
}

