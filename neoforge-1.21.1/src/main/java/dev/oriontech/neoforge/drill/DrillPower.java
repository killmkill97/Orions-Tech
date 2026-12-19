package dev.oriontech.neoforge.drill;

import dev.oriontech.neoforge.machine.PowerTier;
import dev.oriontech.neoforge.machine.PerfectOverclock;

/** 완전 오버클럭: 한 단계마다 전력4배/속도4배. 전압 상한은 해치에서 결정한다. */
public final class DrillPower {
    public static final int MIN_TIER=PowerTier.MV.ordinal();
    public static long power(int tier){ return PerfectOverclock.power(128, MIN_TIER, tier); }
    public static int duration(boolean large,int tier){ return PerfectOverclock.duration(large ? 100 : 200, MIN_TIER, tier); }
    public static int maximum(long voltage){int tier=-1;for(var value:PowerTier.values())if(value.voltage()<=voltage)tier=value.ordinal();return tier;}
    private DrillPower(){}
}
