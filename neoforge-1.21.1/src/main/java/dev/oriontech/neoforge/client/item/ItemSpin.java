package dev.oriontech.neoforge.client.item;

/** 프레임 횟수/월드 틱과 무관한 주기 회전. 시계 값은 호출 측에서 공급한다. */
public record ItemSpin(long periodNanos, float axisX, float axisY, float axisZ, float guiScale, float groundScale, boolean rotateGround) {
    public ItemSpin(long periodNanos, float axisX, float axisY, float axisZ, float guiScale) {
        this(periodNanos, axisX, axisY, axisZ, guiScale, 1F);
    }
    public ItemSpin(long periodNanos,float axisX,float axisY,float axisZ,float guiScale,float groundScale){
        this(periodNanos,axisX,axisY,axisZ,guiScale,groundScale,true);
    }
    public ItemSpin {
        double length = Math.sqrt((double)axisX*axisX+(double)axisY*axisY+(double)axisZ*axisZ);
        if (periodNanos <= 0 || !Double.isFinite(length) || length == 0 || !Float.isFinite(guiScale) || guiScale <= 0
                || !Float.isFinite(groundScale) || groundScale <= 0)
            throw new IllegalArgumentException("Invalid item spin profile");
        axisX /= (float)length; axisY /= (float)length; axisZ /= (float)length;
    }
    public float radians(long elapsedNanos) { return (float)(Math.floorMod(elapsedNanos, periodNanos) / (double)periodNanos * (Math.PI*2)); }
}
