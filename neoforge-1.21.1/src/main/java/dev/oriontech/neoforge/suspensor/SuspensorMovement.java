package dev.oriontech.neoforge.suspensor;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.*;

/** 월드를 변경하지 않고 사용자 본인의 이동 판정에만 국소적인 지지면을 더한다. */
public final class SuspensorMovement {
    private static final String FLOOR="orionstech:suspensor_floor",ACTIVE="orionstech:suspensor_active";
    private SuspensorMovement(){}
    public static void prepare(Player player,boolean active){
        SuspensorStepAssist.update(player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT),active&&!player.isSpectator(),SuspensorSettings.read(player).step());
        var data=player.getPersistentData();data.putBoolean(ACTIVE,active);
        if(!active||!SuspensorSettings.read(player).airWalk()||player.getAbilities().flying||player.isSpectator()||player.isPassenger())data.remove(FLOOR);
        else{
            player.resetFallDistance();
            double feet=player.getBoundingBox().minY;
            double floor=data.contains(FLOOR)?data.getDouble(FLOOR):feet;
            if(player.isShiftKeyDown()||Math.abs(floor-feet)>3||feet<floor-.01)floor=feet;
            else floor=Math.max(floor,feet);
            data.putDouble(FLOOR,floor);
            if(player.isShiftKeyDown()){
                var velocity=player.getDeltaMovement();if(velocity.y<-.15)player.setDeltaMovement(velocity.x,-.15,velocity.z);
                player.resetFallDistance();
            }
        }
    }
    public static boolean active(Player player){return player.getPersistentData().getBoolean(ACTIVE)&&!player.isSpectator()&&!player.isPassenger();}
    public static void reset(Player player){player.getPersistentData().remove(FLOOR);player.getPersistentData().remove(ACTIVE);}
    public static boolean movementEnabled(Player player){var settings=SuspensorSettings.read(player);return active(player)&&(settings.airWalk()||settings.wallClimb());}
    /** 이동 중인 사용자 AABB 주변만 덮으므로 다른 엔티티나 블록 충돌은 변경하지 않는다. */
    public static VoxelShape floor(Entity entity,AABB query){
        if(!(entity instanceof Player player)||!active(player)||!SuspensorSettings.read(player).airWalk()||player.getAbilities().flying||player.isShiftKeyDown()||player.isInWaterOrBubble()||player.isInLava())return Shapes.empty();
        var data=player.getPersistentData();double feet=player.getBoundingBox().minY;
        double height=data.contains(FLOOR)?data.getDouble(FLOOR):feet;
        if(feet>height||height>feet+.01||Math.abs(height-feet)>3)height=feet;
        data.putDouble(FLOOR,height);
        if(query.minY>height+.01||query.maxY<height-.0625)return Shapes.empty();
        return Shapes.create(new AABB(query.minX-1,height-.0625,query.minZ-1,query.maxX+1,height,query.maxZ+1));
    }
    public static boolean wall(Player player){
        if(!active(player)||!SuspensorSettings.read(player).wallClimb()||player.getAbilities().flying)return false;
        var b=player.getBoundingBox();var near=new AABB(b.minX-.04,b.minY+.1,b.minZ-.04,b.maxX+.04,b.maxY-.1,b.maxZ+.04);
        for(var shape:player.level().getBlockCollisions(player,near))if(!shape.isEmpty()&&shape.bounds().intersects(near))return true;
        return false;
    }
}
