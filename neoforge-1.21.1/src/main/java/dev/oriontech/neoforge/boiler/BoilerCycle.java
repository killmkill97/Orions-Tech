package dev.oriontech.neoforge.boiler;

import java.util.function.IntSupplier;

/** 온도는 0.01°C 단위 정수로 저장해 가열/냉각 경계의 부동소수점 오차를 없앤다. */
public final class BoilerCycle {
    public static final int CAPACITY = 8000;
    public static final int AMBIENT = 2000, BOILING = 10000, MAX_HEAT = 50000;
    public static final int RATE = 40;
    private final int rate;
    public BoilerCycle(){this(RATE);}
    public BoilerCycle(int rate){if(rate<=0||rate>CAPACITY)throw new IllegalArgumentException("Invalid boiler rate");this.rate=rate;}
    public int rate(){return rate;}
    private int heat = AMBIENT, burnRemaining, burnTotal, water, steam;
    private boolean ruptured, burning, boiling;

    public int heat() { return heat; }
    public int burnRemaining() { return burnRemaining; }
    public int burnTotal() { return burnTotal; }
    public int water() { return water; }
    public int steam() { return steam; }
    public boolean burning() { return burning; }
    public boolean boiling() { return boiling; }
    public boolean ruptured() { return ruptured; }
    public boolean dryHot() { return water == 0 && heat >= BOILING; }

    /** ignite는 점화 가능한 경우에만 호출하며 실제 연료 1개 소비 후 화로 연소시간을 반환한다. */
    public void tick(IntSupplier ignite) { tick(ignite,false); }
    public void tick(IntSupplier ignite,boolean paused) {
        burning = false; boiling = false;
        if (ruptured) return;
        if(paused){heat=Math.max(AMBIENT,heat-5);return;}
        if (burnRemaining <= 0 && CAPACITY - steam >= rate) {
            burnRemaining = Math.max(0, ignite.getAsInt());
            if (burnRemaining > 0) burnTotal = burnRemaining;
        }
        if (burnRemaining > 0) {
            burning = true;
            burnRemaining = Math.max(0, burnRemaining - 2);
            heat = Math.min(MAX_HEAT, heat + 10);
        } else heat = Math.max(AMBIENT, heat - 5);
        if (heat >= BOILING && water >= rate && CAPACITY - steam >= rate) {
            water -= rate; steam += rate; boiling = true;
        }
    }

    /** 폭발 시 이번에 실제 주입된 물은 파괴 지점에서 소실된다. 조회는 상태를 바꾸지 않는다. */
    public int fillWater(int offered, boolean execute) {
        if (ruptured || offered <= 0) return 0;
        int accepted = Math.min(offered, CAPACITY - water);
        if (execute && accepted > 0) {
            if (dryHot()) { ruptured = true; water = steam = burnRemaining = 0; burning = boiling = false; }
            else water += accepted;
        }
        return accepted;
    }
    public int drainSteam(int requested, boolean execute) {
        int drained = ruptured ? 0 : Math.min(Math.max(0, requested), steam);
        if (execute) steam -= drained;
        return drained;
    }
    public int drainWater(int requested, boolean execute) {
        int drained = ruptured ? 0 : Math.min(Math.max(0, requested), water);
        if (execute) water -= drained;
        return drained;
    }
    public void restore(int heat, int remaining, int total, int water, int steam) {
        this.heat = Math.clamp(heat, AMBIENT, MAX_HEAT);
        this.burnRemaining = Math.max(0, remaining);
        this.burnTotal = Math.max(this.burnRemaining, Math.max(0, total));
        this.water = Math.clamp(water, 0, CAPACITY); this.steam = Math.clamp(steam, 0, CAPACITY);
        ruptured = burning = boiling = false;
    }
}

