package dev.oriontech.neoforge.itempipe;

import dev.oriontech.neoforge.pipe.PipeSize;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** 파이프 바깥을 감싸는 띠와 아이콘 위치. 굵기별로 몸체에 묻히지 않게 계산한다. */
public final class ArmMarkerGeometry {
    private static final double CLEARANCE=.0125;
    private static final AABB[][] BANDS=new AABB[PipeSize.values().length][6];
    private static final Vec3[][][] ICONS=new Vec3[PipeSize.values().length][6][6];
    static {for(var size:PipeSize.values())for(var face:Direction.values()){
        BANDS[size.ordinal()][face.ordinal()]=makeBand(size,face);
        for(var side:Direction.values())if(side.getAxis()!=face.getAxis())ICONS[size.ordinal()][face.ordinal()][side.ordinal()]=makeIcon(size,face,side);
    }}
    public static AABB band(PipeSize size,Direction face){return BANDS[size.ordinal()][face.ordinal()];}
    private static AABB makeBand(PipeSize size,Direction face){
        double half=size.pixels/32D,outer=half+CLEARANCE;
        double center=.5+(half+(.5-half)*.5)*face.getAxisDirection().getStep();
        double width=Math.min(.04,(.5-half)*.25);
        return switch(face.getAxis()){
            case X->new AABB(center-width,.5-outer,.5-outer,center+width,.5+outer,.5+outer);
            case Y->new AABB(.5-outer,center-width,.5-outer,.5+outer,center+width,.5+outer);
            case Z->new AABB(.5-outer,.5-outer,center-width,.5+outer,.5+outer,center+width);
        };
    }
    public static Vec3 icon(PipeSize size,Direction branch,Direction side){
        if(side.getAxis()==branch.getAxis())throw new IllegalArgumentException("Icon must face a branch side");
        return ICONS[size.ordinal()][branch.ordinal()][side.ordinal()];
    }
    private static Vec3 makeIcon(PipeSize size,Direction branch,Direction side){
        var center=band(size,branch).getCenter();double offset=size.pixels/32D+CLEARANCE+.005;
        return center.add(side.getStepX()*offset,side.getStepY()*offset,side.getStepZ()*offset);
    }
    private ArmMarkerGeometry(){}
}
