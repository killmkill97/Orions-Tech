package dev.oriontech.neoforge.transformer;

/** FE 보존 및 틱별 입출력 한도. 방향/모드 변경으로 예산을 초기화하지 않는다. */
public final class TransformerBuffer {
 private long energy,inputTick=Long.MIN_VALUE,outputTick=Long.MIN_VALUE,inputUsed,outputUsed;
    public boolean leakEnergy() {
        if (energy <= 0) return false;
        energy -= dev.oriontech.neoforge.machine.MachineLeakage.loss(energy);
        return true;
    }

 public long energy(){return energy;}
 public long inputUsed(long tick){return inputTick==tick?inputUsed:0;}
 public long outputUsed(long tick){return outputTick==tick?outputUsed:0;}
 public void restore(long amount,long capacity){energy=Math.clamp(amount,0,capacity);}
 public long receive(long tick,long requested,long limit,long capacity,boolean simulate){
  long n=Math.min(Math.max(0,requested),Math.min(Math.max(0,limit-inputUsed(tick)),Math.max(0,capacity-energy)));
  if(!simulate&&n>0){if(inputTick!=tick){inputTick=tick;inputUsed=0;}inputUsed+=n;energy+=n;}return n;
 }
 public long available(long tick,long limit){return Math.min(energy,Math.max(0,limit-outputUsed(tick)));}
 public long extract(long tick,long requested,long limit,boolean simulate){
  long n=Math.min(Math.max(0,requested),available(tick,limit));
  if(!simulate&&n>0){if(outputTick!=tick){outputTick=tick;outputUsed=0;}outputUsed+=n;energy-=n;}return n;
 }
}
