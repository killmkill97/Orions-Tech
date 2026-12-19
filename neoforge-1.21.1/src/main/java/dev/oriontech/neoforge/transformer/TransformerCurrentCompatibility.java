package dev.oriontech.neoforge.transformer;
import dev.gridengineering.energy.PowerEndpoint;
import dev.gridengineering.energy.WireEnergyTransfer;
import java.lang.ref.WeakReference;
import java.util.*;

/** GE의 송신 최대A 판정을 OT 변압기 입력에만 실제 배분 전력 기준으로 보정한다. */
public final class TransformerCurrentCompatibility {
 private static final Map<PowerEndpoint,WeakReference<TransformerBlockEntity>> TARGETS=new com.google.common.collect.MapMaker().weakKeys().makeMap();
 public static void bind(PowerEndpoint endpoint,TransformerBlockEntity transformer){
  if(endpoint==null)return;
  var previous=TARGETS.get(endpoint);if(previous==null||previous.get()!=transformer)TARGETS.put(endpoint,new WeakReference<>(transformer));
 }
 public static boolean hasTargets(){return !TARGETS.isEmpty();}
 public static boolean owns(PowerEndpoint sink){var ref=TARGETS.get(sink);return ref!=null&&ref.get()!=null;}
 public static long current(PowerEndpoint sink,long power,long voltage,long declaredMicroAmps){
  var ref=TARGETS.get(sink);var transformer=ref==null?null:ref.get();
  return transformer!=null?WireEnergyTransfer.toMicroAmps(Math.max(0,power),voltage):declaredMicroAmps;
 }
 /** GE가 simulate로 확인한 각 수신기의 배분량을 검사하며, 실제 전력/예산은 수정하지 않는다. */
 public static boolean fails(List<? extends WireSinkView> sinks,long[] allocations,long available,long voltage,long sourceAmps){
  return fails(sinks,allocations,available,voltage,sourceAmps,false);
 }
 public static boolean fails(List<? extends WireSinkView> sinks,long[] allocations,long available,long voltage,long sourceAmps,boolean demandLimitedSource){
  long declared=sourceAmps<=0?0:sourceAmps>Long.MAX_VALUE/1_000_000?Long.MAX_VALUE:sourceAmps*1_000_000;
  if(declared<=0)return false;
  for(int i=0;i<allocations.length;i++){
   long power=Math.min(available,allocations[i]);if(power<=0)continue;
   var sink=sinks.get(i).orionstech$endpoint();long actual=demandLimitedSource?WireEnergyTransfer.toMicroAmps(power,voltage):current(sink,power,voltage,declared);
   if(actual>sink.maximumInputMicroAmps(voltage)){sink.failFromInputOvercurrent(voltage,actual);return true;}
  }return false;
 }
 private TransformerCurrentCompatibility(){}
}


