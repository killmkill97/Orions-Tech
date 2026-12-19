package dev.oriontech.neoforge.redstone;

/** Read only the last complete tick, regardless of the order in which sources tick. */
public final class PowerSample {
    private long tick=Long.MIN_VALUE,current,previous;
    public void record(long now,long amount){
        if(now!=tick){
            previous=tick==now-1?current:0;
            current=0;
            tick=now;
        }
        current+=amount;
    }
    public long previous(long now){return tick==now?previous:tick==now-1?current:0;}
}
