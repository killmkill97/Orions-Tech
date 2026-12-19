package dev.oriontech.neoforge.suspensor;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/** 플레이어별 서버 설정. 키 자체는 각 클라이언트의 전용 설정 파일에 둔다. */
public record SuspensorSettings(boolean flight,boolean airWalk,boolean wallClimb,int speed,int step){
    public static final String KEY="orionstech:suspensor_settings";
    public static final SuspensorSettings DEFAULT=new SuspensorSettings(true,false,false,100,0);
    public SuspensorSettings(boolean flight,boolean airWalk,boolean wallClimb,int speed){this(flight,airWalk,wallClimb,speed,0);}
    public SuspensorSettings {speed=Math.clamp(Math.round(Math.clamp(speed,25,400)/25F)*25,25,400);step=Math.clamp(step,0,4);}
    public static SuspensorSettings read(Player player){return read(player.getPersistentData());}
    public static SuspensorSettings read(CompoundTag root){
        if(!root.contains(KEY))return DEFAULT;
        var tag=root.getCompound(KEY);return new SuspensorSettings(tag.getBoolean("flight"),tag.getBoolean("air_walk"),tag.getBoolean("wall_climb"),tag.getInt("speed"),tag.getInt("step"));
    }
    public void save(Player player){save(player.getPersistentData());}
    public void save(CompoundTag root){var tag=new CompoundTag();tag.putBoolean("flight",flight);tag.putBoolean("air_walk",airWalk);tag.putBoolean("wall_climb",wallClimb);tag.putInt("speed",speed);tag.putInt("step",step);root.put(KEY,tag);}
    public SuspensorSettings speedBy(int direction){return new SuspensorSettings(flight,airWalk,wallClimb,speed+25*Integer.signum(direction),step);}
    public SuspensorSettings stepBy(int direction){return new SuspensorSettings(flight,airWalk,wallClimb,speed,step+Integer.signum(direction));}
}
