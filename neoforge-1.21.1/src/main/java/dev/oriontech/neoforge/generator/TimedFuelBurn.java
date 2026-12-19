package dev.oriontech.neoforge.generator;

/** 미리 소비한 연료의 발전량을 보존한다. 출력 여유가 없으면 잔량이 줄지 않는다. */
public final class TimedFuelBurn {
 private long remaining,perTick;
 private int parallels;
 public boolean active(){return remaining>0;}
 public long remaining(){return remaining;}
 public long perTick(){return perTick;}
 public int parallels(){return parallels;}
 public int begin(int available,int fluidAmount,int energy,int ticks,long output,long capacity,long stored){
  if(active()||available<0||fluidAmount<1||energy<1||ticks<1)return 0;
  long count=Math.min(output/energy,Math.min(available/fluidAmount,Math.max(0,capacity-stored)/energy));
  if(count<=0)return 0;
  perTick=count*energy;remaining=Math.multiplyExact(perTick,ticks);parallels=(int)count;
  return Math.toIntExact(count*fluidAmount);
 }
 public long generate(long room){
  long amount=Math.min(Math.max(0,room),Math.min(perTick,remaining));remaining-=amount;return amount;
 }
 public void restore(long left,long rate,int count){
  if(left<=0||rate<=0||count<=0){remaining=perTick=0;parallels=0;return;}
  remaining=left;perTick=rate;parallels=count;
 }
}
