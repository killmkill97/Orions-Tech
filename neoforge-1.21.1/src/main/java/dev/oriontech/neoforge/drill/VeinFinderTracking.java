package dev.oriontech.neoforge.drill;

/** 북쪽 고정 지도 위의 연속 좌표. 음수 위치도 블록으로 반올림하지 않는다. */
public final class VeinFinderTracking {
    public record Marker(double x,double y,float rotation){
        public boolean inside(){return x>=0&&x<VeinFinderData.SIDE&&y>=0&&y<VeinFinderData.SIDE;}
    }
    public static Marker marker(VeinFinderData survey,double x,double z,float yaw){
        return new Marker(x/16.0-(survey.centerX()-VeinFinderData.RADIUS),z/16.0-(survey.centerZ()-VeinFinderData.RADIUS),yaw+180);
    }
    private VeinFinderTracking(){}
}
